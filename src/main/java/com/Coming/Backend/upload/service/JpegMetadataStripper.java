package com.Coming.Backend.upload.service;

import com.Coming.Backend.upload.service.ImageMetadataStripper.MalformedImageException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * JPEG 메타데이터 제거. SOS 뒤 압축 데이터 사이에 나오는 세그먼트까지 표지를 따라가며
 * APP1(EXIF·XMP)·APP13(IPTC)·COM·APP2 MPF를 버리고 EOI 뒤 바이트(MPF 보조 이미지 등)를 잘라낸다.
 * APP0·APP2 ICC·APP14 등 색 표현에 필요한 세그먼트는 남긴다. SOS 전에 EOI가 나오면(이미지 데이터 없음) 깨진 파일로 본다.
 * EXIF 방향값이 1이 아니면 방향값만 담은 최소 APP1을 다시 넣어 회전이 유지되게 한다.
 */
final class JpegMetadataStripper {

    private static final int SOS = 0xDA;
    private static final int EOI = 0xD9;
    private static final int APP0 = 0xE0;
    private static final int APP1 = 0xE1;
    private static final int APP2 = 0xE2;
    private static final int APP13 = 0xED;
    private static final int COM = 0xFE;

    private static final byte[] EXIF_HEADER = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] MPF_HEADER = "MPF\0".getBytes(StandardCharsets.ISO_8859_1);
    private static final int ORIENTATION_TAG = 0x0112;
    private static final int TIFF_TYPE_SHORT = 3;
    private static final int DEFAULT_ORIENTATION = 1;

    private final byte[] data;
    private final ByteArrayOutputStream out;
    private int position = 2;
    private int orientationInsertAt = 2;
    private int orientation = DEFAULT_ORIENTATION;
    private boolean orientationFound;
    private boolean scanFound;

    private JpegMetadataStripper(byte[] data) {
        this.data = data;
        this.out = new ByteArrayOutputStream(data.length);
    }

    static byte[] strip(byte[] data) {
        return new JpegMetadataStripper(data).run();
    }

    private byte[] run() {
        out.write(0xFF);
        out.write(0xD8);
        boolean firstSegment = true;
        while (true) {
            int marker = readMarker();
            if (marker == EOI) {
                require(scanFound);
                out.write(0xFF);
                out.write(EOI);
                return withOrientation(out.toByteArray());
            }
            if (isStandalone(marker)) {
                writeMarker(marker);
                continue;
            }
            int segmentStart = position;
            int segmentLength = readSegmentLength();
            handleSegment(marker, segmentStart, segmentLength);
            if (firstSegment && marker == APP0) {
                orientationInsertAt = out.size();
            }
            firstSegment = false;
            if (marker == SOS) {
                scanFound = true;
                copyEntropyCodedData();
            }
        }
    }

    /** 채움 바이트(FF)를 건너뛰고 다음 표지를 읽는다. */
    private int readMarker() {
        require(position < data.length && unsigned(data[position]) == 0xFF);
        while (position < data.length && unsigned(data[position]) == 0xFF) {
            position++;
        }
        require(position < data.length);
        int marker = unsigned(data[position++]);
        require(marker != 0x00 && marker != 0xD8);
        return marker;
    }

    /** 길이 필드가 없는 표지: TEM, RST0~7. */
    private static boolean isStandalone(int marker) {
        return marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7);
    }

    private int readSegmentLength() {
        require(position + 2 <= data.length);
        int length = (unsigned(data[position]) << 8) | unsigned(data[position + 1]);
        require(length >= 2 && position + length <= data.length);
        position += length;
        return length;
    }

    private void handleSegment(int marker, int start, int length) {
        if (marker == APP1) {
            recordOrientation(start + 2, start + length);
            return;
        }
        if (marker == APP13 || marker == COM || (marker == APP2 && startsWith(start + 2, start + length, MPF_HEADER))) {
            return;
        }
        writeMarker(marker);
        out.write(data, start, length);
    }

    /**
     * SOS 뒤 압축 데이터를 다음 표지 직전까지 복사한다. FF00(스터핑)과 RST0~7은 압축 데이터의 일부다.
     */
    private void copyEntropyCodedData() {
        int start = position;
        while (true) {
            require(position + 1 < data.length);
            if (unsigned(data[position]) != 0xFF) {
                position++;
                continue;
            }
            int next = unsigned(data[position + 1]);
            if (next == 0x00 || (next >= 0xD0 && next <= 0xD7)) {
                position += 2;
                continue;
            }
            out.write(data, start, position - start);
            return;
        }
    }

    private void writeMarker(int marker) {
        out.write(0xFF);
        out.write(marker);
    }

    // -------------------------------------------------------------------------
    // EXIF 방향값
    // -------------------------------------------------------------------------

    /** 첫 EXIF APP1의 IFD0에서 방향값을 읽는다. 읽을 수 없으면 기본값(1)으로 둔다. */
    private void recordOrientation(int payloadStart, int payloadEnd) {
        if (orientationFound || !startsWith(payloadStart, payloadEnd, EXIF_HEADER)) {
            return;
        }
        orientationFound = true;
        int tiff = payloadStart + EXIF_HEADER.length;
        if (tiff + 8 > payloadEnd) {
            return;
        }
        boolean bigEndian = data[tiff] == 'M' && data[tiff + 1] == 'M';
        boolean littleEndian = data[tiff] == 'I' && data[tiff + 1] == 'I';
        if (!bigEndian && !littleEndian) {
            return;
        }
        long ifdOffset = readUInt32(tiff + 4, bigEndian);
        if (ifdOffset < 8 || tiff + ifdOffset + 2 > payloadEnd) {
            return;
        }
        int ifd = tiff + (int) ifdOffset;
        int entryCount = readUInt16(ifd, bigEndian);
        for (int entry = ifd + 2; entry + 12 <= payloadEnd && entry < ifd + 2 + entryCount * 12; entry += 12) {
            if (readUInt16(entry, bigEndian) == ORIENTATION_TAG && readUInt16(entry + 2, bigEndian) == TIFF_TYPE_SHORT) {
                int value = readUInt16(entry + 8, bigEndian);
                orientation = value >= 1 && value <= 8 ? value : DEFAULT_ORIENTATION;
                return;
            }
        }
    }

    private byte[] withOrientation(byte[] stripped) {
        if (orientation == DEFAULT_ORIENTATION) {
            return stripped;
        }
        byte[] app1 = orientationApp1(orientation);
        byte[] result = Arrays.copyOf(stripped, stripped.length + app1.length);
        System.arraycopy(app1, 0, result, orientationInsertAt, app1.length);
        System.arraycopy(stripped, orientationInsertAt, result, orientationInsertAt + app1.length,
                stripped.length - orientationInsertAt);
        return result;
    }

    /** IFD0에 Orientation 태그 하나만 담은 APP1 세그먼트 (빅엔디언 TIFF). */
    static byte[] orientationApp1(int orientation) {
        byte[] tiff = {
                'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08,
                0x00, 0x01,
                0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, (byte) orientation, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00
        };
        int length = 2 + EXIF_HEADER.length + tiff.length;
        ByteArrayOutputStream segment = new ByteArrayOutputStream(length + 2);
        segment.write(0xFF);
        segment.write(APP1);
        segment.write(length >> 8);
        segment.write(length & 0xFF);
        segment.writeBytes(EXIF_HEADER);
        segment.writeBytes(tiff);
        return segment.toByteArray();
    }

    // -------------------------------------------------------------------------
    // 바이트 읽기
    // -------------------------------------------------------------------------

    private boolean startsWith(int start, int end, byte[] prefix) {
        return end - start >= prefix.length
                && Arrays.equals(data, start, start + prefix.length, prefix, 0, prefix.length);
    }

    private int readUInt16(int offset, boolean bigEndian) {
        return bigEndian
                ? (unsigned(data[offset]) << 8) | unsigned(data[offset + 1])
                : (unsigned(data[offset + 1]) << 8) | unsigned(data[offset]);
    }

    private long readUInt32(int offset, boolean bigEndian) {
        return bigEndian
                ? ((long) readUInt16(offset, true) << 16) | readUInt16(offset + 2, true)
                : ((long) readUInt16(offset + 2, false) << 16) | readUInt16(offset, false);
    }

    private static int unsigned(byte value) {
        return value & 0xFF;
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new MalformedImageException();
        }
    }
}
