package com.Coming.Backend.upload.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.Coming.Backend.upload.entity.ImageContentType;
import com.Coming.Backend.upload.service.ImageMetadataStripper.MalformedImageException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;

class ImageMetadataStripperTest {

    private final ImageMetadataStripper stripper = new ImageMetadataStripper();

    // -------------------------------------------------------------------------
    // detect
    // -------------------------------------------------------------------------

    @Test
    void should_detect_jpeg_when_soi_marker_given() {
        // given
        byte[] data = jpeg();

        // when & then
        assertThat(stripper.detect(data)).contains(ImageContentType.JPEG);
    }

    @Test
    void should_detect_png_when_png_signature_given() {
        // given
        byte[] data = png(false);

        // when & then
        assertThat(stripper.detect(data)).contains(ImageContentType.PNG);
    }

    @Test
    void should_detect_webp_when_riff_webp_header_given() {
        // given
        byte[] data = webp(false);

        // when & then
        assertThat(stripper.detect(data)).contains(ImageContentType.WEBP);
    }

    @Test
    void should_return_empty_when_gif_signature_given() {
        // given
        byte[] data = "GIF89a....".getBytes(StandardCharsets.US_ASCII);

        // when & then
        assertThat(stripper.detect(data)).isEmpty();
    }

    @Test
    void should_return_empty_when_data_shorter_than_signature() {
        // given
        byte[] data = {(byte) 0xFF, (byte) 0xD8};

        // when & then
        assertThat(stripper.detect(data)).isEmpty();
    }

    // -------------------------------------------------------------------------
    // strip — JPEG
    // -------------------------------------------------------------------------

    @Test
    void should_remove_app1_segments_when_jpeg_has_exif_and_xmp() {
        // given
        byte[] data = jpeg(segment(0xE1, exif(null)), segment(0xE1, ascii("http://ns.adobe.com/xap/1.0/\0<x/>")));

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(jpeg());
    }

    @Test
    void should_remove_iptc_comment_and_mpf_segments_when_jpeg_has_them() {
        // given
        byte[] data = jpeg(segment(0xED, ascii("Photoshop 3.0\0city=Seoul")),
                segment(0xFE, ascii("taken at home")),
                segment(0xE2, ascii("MPF\0MM\0*")));

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(jpeg());
    }

    @Test
    void should_keep_icc_profile_and_adobe_segments_when_jpeg_has_them() {
        // given
        byte[] icc = segment(0xE2, ascii("ICC_PROFILE\0\1\1data"));
        byte[] adobe = segment(0xEE, ascii("Adobe\0\1"));
        byte[] data = jpeg(icc, adobe);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(data);
    }

    @Test
    void should_keep_bytes_when_jpeg_has_no_metadata() {
        // given
        byte[] data = jpeg();

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(data);
    }

    @Test
    void should_keep_stuffed_bytes_and_restart_markers_in_entropy_data() {
        // given
        byte[] scan = {0x12, (byte) 0xFF, 0x00, 0x34, (byte) 0xFF, (byte) 0xD3, 0x56};
        byte[] data = concat(SOI, segment(0xDA, new byte[]{1, 2}), scan, EOI);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(data);
    }

    @Test
    void should_remove_metadata_between_progressive_scans() {
        // given
        byte[] firstScan = concat(segment(0xDA, new byte[]{1, 2}), new byte[]{0x11, 0x22});
        byte[] secondScan = concat(segment(0xDA, new byte[]{3, 4}), new byte[]{0x33});
        byte[] data = concat(SOI, firstScan, segment(0xE1, exif(null)), segment(0xFE, ascii("c")), secondScan, EOI);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(concat(SOI, firstScan, secondScan, EOI));
    }

    @Test
    void should_drop_bytes_after_eoi_when_jpeg_has_appended_image() {
        // given
        byte[] appended = concat(SOI, segment(0xE1, exif(null)), EOI);
        byte[] data = concat(jpeg(), appended);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(jpeg());
    }

    @Test
    void should_reinsert_minimal_orientation_app1_after_app0_when_orientation_not_1() {
        // given
        byte[] data = jpeg(segment(0xE1, exif(6)));

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        byte[] expected = concat(SOI, APP0, JpegMetadataStripper.orientationApp1(6), Arrays.copyOfRange(jpeg(), 2 + APP0.length, jpeg().length));
        assertThat(stripped).isEqualTo(expected);
    }

    @Test
    void should_read_orientation_when_exif_is_little_endian() {
        // given
        byte[] data = concat(SOI, segment(0xE1, littleEndianExif(8)), DQT, SCAN, EOI);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(concat(SOI, JpegMetadataStripper.orientationApp1(8), DQT, SCAN, EOI));
    }

    @Test
    void should_not_insert_orientation_when_orientation_is_1() {
        // given
        byte[] data = jpeg(segment(0xE1, exif(1)));

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.JPEG);

        // then
        assertThat(stripped).isEqualTo(jpeg());
    }

    @Test
    void should_build_orientation_app1_with_single_ifd0_entry() {
        // when
        byte[] app1 = JpegMetadataStripper.orientationApp1(6);

        // then
        assertThat(app1).isEqualTo(segment(0xE1, exif(6)));
    }

    @Test
    void should_throw_malformed_when_jpeg_segment_length_exceeds_file() {
        // given
        byte[] data = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x40, 0x01};

        // when & then
        assertThatThrownBy(() -> stripper.strip(data, ImageContentType.JPEG))
                .isInstanceOf(MalformedImageException.class);
    }

    @Test
    void should_throw_malformed_when_jpeg_eoi_comes_before_sos() {
        // given
        byte[] data = concat(SOI, APP0, DQT, EOI);

        // when & then
        assertThatThrownBy(() -> stripper.strip(data, ImageContentType.JPEG))
                .isInstanceOf(MalformedImageException.class);
    }

    @Test
    void should_throw_malformed_when_jpeg_has_no_eoi() {
        // given
        byte[] data = concat(SOI, APP0, DQT, SCAN);

        // when & then
        assertThatThrownBy(() -> stripper.strip(data, ImageContentType.JPEG))
                .isInstanceOf(MalformedImageException.class);
    }

    // -------------------------------------------------------------------------
    // strip — PNG
    // -------------------------------------------------------------------------

    @Test
    void should_remove_exif_and_text_chunks_when_png_has_metadata() {
        // given
        byte[] data = png(true);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.PNG);

        // then
        assertThat(stripped).isEqualTo(png(false));
    }

    @Test
    void should_drop_trailing_bytes_when_png_has_data_after_iend() {
        // given
        byte[] data = concat(png(false), ascii("GPS=37.5,127.0"));

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.PNG);

        // then
        assertThat(stripped).isEqualTo(png(false));
    }

    @Test
    void should_throw_malformed_when_png_has_no_iend() {
        // given
        byte[] data = Arrays.copyOf(png(false), png(false).length - 12);

        // when & then
        assertThatThrownBy(() -> stripper.strip(data, ImageContentType.PNG))
                .isInstanceOf(MalformedImageException.class);
    }

    // -------------------------------------------------------------------------
    // strip — WebP
    // -------------------------------------------------------------------------

    @Test
    void should_remove_exif_xmp_chunks_and_clear_vp8x_flags_when_webp_has_metadata() {
        // given
        byte[] data = webp(true);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.WEBP);

        // then
        assertThat(stripped).isEqualTo(webp(false));
    }

    @Test
    void should_keep_bytes_when_webp_has_no_metadata() {
        // given
        byte[] data = webp(false);

        // when
        byte[] stripped = stripper.strip(data, ImageContentType.WEBP);

        // then
        assertThat(stripped).isEqualTo(data);
    }

    @Test
    void should_throw_malformed_when_webp_riff_size_exceeds_file() {
        // given
        byte[] data = webp(false);
        data[4] = (byte) 0x7F;

        // when & then
        assertThatThrownBy(() -> stripper.strip(data, ImageContentType.WEBP))
                .isInstanceOf(MalformedImageException.class);
    }

    // -------------------------------------------------------------------------
    // fixtures
    // -------------------------------------------------------------------------

    private static final byte[] SOI = {(byte) 0xFF, (byte) 0xD8};
    private static final byte[] EOI = {(byte) 0xFF, (byte) 0xD9};
    private static final byte[] APP0 = segment(0xE0, ascii("JFIF\0\1\1"));
    private static final byte[] DQT = segment(0xDB, new byte[]{0, 1, 2, 3});
    private static final byte[] SCAN = concat(segment(0xDA, new byte[]{1, 1, 0}),
            new byte[]{0x55, 0x66, (byte) 0xFF, 0x00, 0x77});

    /** SOI · APP0 · (추가 세그먼트) · DQT · SOS + 압축 데이터 · EOI */
    private static byte[] jpeg(byte[]... extraSegments) {
        return concat(SOI, APP0, concat(extraSegments), DQT, SCAN, EOI);
    }

    /** 빅엔디언 EXIF. orientation이 null이면 IFD0에 다른 태그(Make)만 둔다. */
    private static byte[] exif(Integer orientation) {
        int tag = orientation == null ? 0x010F : 0x0112;
        int value = orientation == null ? 0 : orientation;
        return concat(ascii("Exif\0\0"), new byte[]{
                'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08,
                0x00, 0x01,
                (byte) (tag >> 8), (byte) tag, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, (byte) value, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00});
    }

    private static byte[] littleEndianExif(int orientation) {
        return concat(ascii("Exif\0\0"), new byte[]{
                'I', 'I', 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00,
                0x02, 0x00,
                0x0F, 0x01, 0x02, 0x00, 0x01, 0x00, 0x00, 0x00, 0x41, 0x00, 0x00, 0x00,
                0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, (byte) orientation, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00});
    }

    private static byte[] segment(int marker, byte[] payload) {
        int length = payload.length + 2;
        return concat(new byte[]{(byte) 0xFF, (byte) marker, (byte) (length >> 8), (byte) length}, payload);
    }

    private static byte[] png(boolean withMetadata) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        out.writeBytes(pngChunk("IHDR", new byte[13]));
        if (withMetadata) {
            out.writeBytes(pngChunk("eXIf", ascii("MM\0*GPS")));
            out.writeBytes(pngChunk("tEXt", ascii("Comment\0secret")));
            out.writeBytes(pngChunk("iTXt", ascii("XML:com.adobe.xmp\0\0\0\0\0<x/>")));
        }
        out.writeBytes(pngChunk("IDAT", new byte[]{1, 2, 3}));
        if (withMetadata) {
            out.writeBytes(pngChunk("zTXt", ascii("Author\0\0xx")));
        }
        out.writeBytes(pngChunk("IEND", new byte[0]));
        return out.toByteArray();
    }

    private static byte[] pngChunk(String type, byte[] payload) {
        byte[] typeBytes = ascii(type);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(payload);
        long crcValue = crc.getValue();
        return concat(uint32BigEndian(payload.length), typeBytes, payload, uint32BigEndian(crcValue));
    }

    private static byte[] webp(boolean withMetadata) {
        byte vp8xFlags = withMetadata ? (byte) (0x10 | 0x08 | 0x04) : (byte) 0x10;
        byte[] vp8xPayload = {vp8xFlags, 0, 0, 0, 9, 0, 0, 9, 0, 0};
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        chunks.writeBytes(webpChunk("VP8X", vp8xPayload));
        chunks.writeBytes(webpChunk("VP8L", new byte[]{0x2F, 1, 2}));
        if (withMetadata) {
            chunks.writeBytes(webpChunk("EXIF", ascii("MM\0*GPS")));
            chunks.writeBytes(webpChunk("XMP ", ascii("<x:xmpmeta/>")));
        }
        byte[] body = chunks.toByteArray();
        return concat(ascii("RIFF"), uint32LittleEndian(body.length + 4), ascii("WEBP"), body);
    }

    private static byte[] webpChunk(String fourCc, byte[] payload) {
        byte[] padding = payload.length % 2 == 1 ? new byte[1] : new byte[0];
        return concat(ascii(fourCc), uint32LittleEndian(payload.length), payload, padding);
    }

    private static byte[] uint32BigEndian(long value) {
        return new byte[]{(byte) (value >> 24), (byte) (value >> 16), (byte) (value >> 8), (byte) value};
    }

    private static byte[] uint32LittleEndian(long value) {
        return new byte[]{(byte) value, (byte) (value >> 8), (byte) (value >> 16), (byte) (value >> 24)};
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
