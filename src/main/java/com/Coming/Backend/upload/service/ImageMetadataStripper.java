package com.Coming.Backend.upload.service;

import com.Coming.Backend.upload.entity.ImageContentType;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 이미지 앞부분 시그니처로 형식을 판별하고, 다시 인코딩하지 않고 메타데이터 블록만 잘라낸다
 * (uploads.md complete 비고).
 * <ul>
 *   <li>JPEG: APP1 세그먼트(EXIF·XMP). 첫 SOS 이후의 압축 데이터는 그대로 둔다</li>
 *   <li>PNG: {@code eXIf}·{@code tEXt}·{@code zTXt}·{@code iTXt} 청크. IEND 뒤의 바이트는 버린다</li>
 *   <li>WebP: {@code EXIF}·{@code XMP } 청크와 VP8X의 해당 플래그. RIFF 범위 밖의 바이트는 버린다</li>
 * </ul>
 */
@Component
public class ImageMetadataStripper {

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final Set<String> PNG_METADATA_CHUNKS = Set.of("eXIf", "tEXt", "zTXt", "iTXt");
    private static final Set<String> WEBP_METADATA_CHUNKS = Set.of("EXIF", "XMP ");

    private static final int JPEG_APP1 = 0xE1;
    private static final int JPEG_SOS = 0xDA;
    private static final int WEBP_VP8X_EXIF_FLAG = 0x08;
    private static final int WEBP_VP8X_XMP_FLAG = 0x04;

    /**
     * 파일 앞부분 시그니처로 형식을 판별한다. 허용 형식이 아니면 빈 값.
     */
    public Optional<ImageContentType> detect(byte[] data) {
        if (startsWith(data, 0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return Optional.of(ImageContentType.JPEG);
        }
        if (startsWith(data, 0, PNG_SIGNATURE)) {
            return Optional.of(ImageContentType.PNG);
        }
        if (startsWith(data, 0, ascii("RIFF")) && startsWith(data, 8, ascii("WEBP"))) {
            return Optional.of(ImageContentType.WEBP);
        }
        return Optional.empty();
    }

    /**
     * 메타데이터 블록을 잘라낸 바이트를 돌려준다. 메타데이터가 없으면 내용이 같은 배열을 돌려준다.
     *
     * @throws MalformedImageException 구조가 깨져 블록을 끝까지 읽을 수 없는 경우
     */
    public byte[] strip(byte[] data, ImageContentType type) {
        return switch (type) {
            case JPEG -> stripJpeg(data);
            case PNG -> stripPng(data);
            case WEBP -> stripWebp(data);
        };
    }

    private byte[] stripJpeg(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        out.write(0xFF);
        out.write(0xD8);
        int i = 2;
        while (true) {
            require(i < data.length && unsigned(data[i]) == 0xFF);
            while (i < data.length && unsigned(data[i]) == 0xFF) {
                i++;
            }
            require(i < data.length);
            int marker = unsigned(data[i++]);
            if (isStandaloneJpegMarker(marker)) {
                out.write(0xFF);
                out.write(marker);
                continue;
            }
            require(i + 2 <= data.length);
            int segmentLength = (unsigned(data[i]) << 8) | unsigned(data[i + 1]);
            require(segmentLength >= 2 && i + segmentLength <= data.length);
            if (marker != JPEG_APP1) {
                out.write(0xFF);
                out.write(marker);
                out.write(data, i, segmentLength);
            }
            i += segmentLength;
            if (marker == JPEG_SOS) {
                out.write(data, i, data.length - i);
                return out.toByteArray();
            }
        }
    }

    /** 길이 필드가 없는 표지: TEM, RST0~7. SOI·EOI가 SOS 전에 나오면 깨진 파일로 본다. */
    private boolean isStandaloneJpegMarker(int marker) {
        require(marker != 0xD8 && marker != 0xD9 && marker != 0x00);
        return marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7);
    }

    private byte[] stripPng(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        out.write(data, 0, PNG_SIGNATURE.length);
        int i = PNG_SIGNATURE.length;
        while (true) {
            require(i + 8 <= data.length);
            long dataLength = readUInt32BigEndian(data, i);
            String type = new String(data, i + 4, 4, StandardCharsets.ISO_8859_1);
            long chunkLength = 12 + dataLength;
            require(i + chunkLength <= data.length);
            if (!PNG_METADATA_CHUNKS.contains(type)) {
                out.write(data, i, (int) chunkLength);
            }
            i += (int) chunkLength;
            if (type.equals("IEND")) {
                return out.toByteArray();
            }
        }
    }

    private byte[] stripWebp(byte[] data) {
        require(data.length >= 12);
        long riffEnd = 8 + readUInt32LittleEndian(data, 4);
        require(riffEnd <= data.length);
        ByteArrayOutputStream chunks = new ByteArrayOutputStream(data.length);
        int i = 12;
        while (i < riffEnd) {
            require(i + 8 <= riffEnd);
            String fourCc = new String(data, i, 4, StandardCharsets.ISO_8859_1);
            long payloadLength = readUInt32LittleEndian(data, i + 4);
            long chunkLength = Math.min(8 + payloadLength + (payloadLength & 1), riffEnd - i);
            require(i + 8 + payloadLength <= riffEnd);
            if (!WEBP_METADATA_CHUNKS.contains(fourCc)) {
                byte[] chunk = Arrays.copyOfRange(data, i, i + (int) chunkLength);
                if (fourCc.equals("VP8X") && payloadLength > 0) {
                    chunk[8] = (byte) (chunk[8] & ~(WEBP_VP8X_EXIF_FLAG | WEBP_VP8X_XMP_FLAG));
                }
                chunks.writeBytes(chunk);
            }
            i += (int) chunkLength;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(chunks.size() + 12);
        out.writeBytes(ascii("RIFF"));
        writeUInt32LittleEndian(out, chunks.size() + 4L);
        out.writeBytes(ascii("WEBP"));
        out.writeBytes(chunks.toByteArray());
        return out.toByteArray();
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        if (data.length < offset + prefix.length) {
            return false;
        }
        return Arrays.equals(data, offset, offset + prefix.length, prefix, 0, prefix.length);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static int unsigned(byte value) {
        return value & 0xFF;
    }

    private static long readUInt32BigEndian(byte[] data, int offset) {
        return ((long) unsigned(data[offset]) << 24) | (unsigned(data[offset + 1]) << 16)
                | (unsigned(data[offset + 2]) << 8) | unsigned(data[offset + 3]);
    }

    private static long readUInt32LittleEndian(byte[] data, int offset) {
        return ((long) unsigned(data[offset + 3]) << 24) | (unsigned(data[offset + 2]) << 16)
                | (unsigned(data[offset + 1]) << 8) | unsigned(data[offset]);
    }

    private static void writeUInt32LittleEndian(ByteArrayOutputStream out, long value) {
        out.write((int) (value & 0xFF));
        out.write((int) ((value >> 8) & 0xFF));
        out.write((int) ((value >> 16) & 0xFF));
        out.write((int) ((value >> 24) & 0xFF));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new MalformedImageException();
        }
    }

    /**
     * 이미지 구조가 깨져 메타데이터 블록을 끝까지 확인할 수 없음.
     */
    public static class MalformedImageException extends RuntimeException {

        public MalformedImageException() {
            super("이미지 구조를 읽을 수 없습니다.");
        }
    }
}
