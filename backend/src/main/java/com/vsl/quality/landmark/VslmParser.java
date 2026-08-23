package com.vsl.quality.landmark;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

@Component
public final class VslmParser {

    public static final int MAX_PAYLOAD_BYTES = 10 * 1024 * 1024;

    private static final int POINTS_PER_FRAME = 75;
    private static final int VALUES_PER_POINT = 4;
    private static final int LEFT_WRIST_POINT = 33;
    private static final int RIGHT_WRIST_POINT = 54;
    private static final int MAX_HEADER_BYTES = 64 * 1024;
    private static final List<String> REQUIRED_HEADER_FIELDS = List.of(
            "format", "version", "participant_code", "sign_code", "label_index",
            "frame_count", "point_layout", "values_per_point", "duration_ms", "fps_avg",
            "video_width", "video_height", "recorded_at", "recorder_version");

    private final ObjectMapper objectMapper;

    public VslmParser(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    // EARS[FR-008]: Parse the canonical VSLM payload before quality evaluation.
    public VslmData parse(byte[] payload) {
        if (payload == null || payload.length < Integer.BYTES) {
            throw invalid("payload length is too short");
        }
        if (payload.length > MAX_PAYLOAD_BYTES) {
            throw invalid("payload length exceeds 10 MiB");
        }

        try {
            ByteBuffer buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);
            long unsignedHeaderLength = Integer.toUnsignedLong(buffer.getInt());
            if (unsignedHeaderLength == 0 || unsignedHeaderLength > MAX_HEADER_BYTES
                    || unsignedHeaderLength > buffer.remaining()) {
                throw invalid("header length is invalid");
            }

            int headerLength = Math.toIntExact(unsignedHeaderLength);
            byte[] headerBytes = new byte[headerLength];
            buffer.get(headerBytes);
            JsonNode header = parseHeader(headerBytes);
            int frameCount = requiredPositiveInt(header, "frame_count");
            int labelIndex = requiredNonNegativeInt(header, "label_index");
            validateHeaderContract(header);
            validatePayloadLength(payload.length, headerLength, frameCount);

            double[] leftX = new double[frameCount];
            double[] leftY = new double[frameCount];
            double[] rightX = new double[frameCount];
            double[] rightY = new double[frameCount];
            for (int frame = 0; frame < frameCount; frame++) {
                for (int point = 0; point < POINTS_PER_FRAME; point++) {
                    float x = buffer.getFloat();
                    float y = buffer.getFloat();
                    buffer.getFloat(); // z
                    buffer.getFloat(); // visibility; group mask is the validity contract
                    if (point == LEFT_WRIST_POINT) {
                        leftX[frame] = x;
                        leftY[frame] = y;
                    } else if (point == RIGHT_WRIST_POINT) {
                        rightX[frame] = x;
                        rightY[frame] = y;
                    }
                }
            }

            double[] timestamps = new double[frameCount];
            boolean monotonic = true;
            for (int frame = 0; frame < frameCount; frame++) {
                timestamps[frame] = buffer.getFloat();
                if (!Double.isFinite(timestamps[frame])
                        || (frame > 0 && timestamps[frame] < timestamps[frame - 1])) {
                    monotonic = false;
                }
            }

            boolean[] leftValid = new boolean[frameCount];
            boolean[] rightValid = new boolean[frameCount];
            for (int frame = 0; frame < frameCount; frame++) {
                int poseMask = Byte.toUnsignedInt(buffer.get());
                int leftMask = Byte.toUnsignedInt(buffer.get());
                int rightMask = Byte.toUnsignedInt(buffer.get());
                if (!binaryMask(poseMask) || !binaryMask(leftMask) || !binaryMask(rightMask)) {
                    throw invalid("mask values must be 0 or 1");
                }
                leftValid[frame] = leftMask == 1
                        && finitePoint(leftX[frame], leftY[frame]);
                rightValid[frame] = rightMask == 1
                        && finitePoint(rightX[frame], rightY[frame]);
            }

            double duration = timestamps[frameCount - 1] - timestamps[0];
            OptionalDouble trajectory = trajectoryScore(
                    timestamps, leftX, leftY, leftValid, rightX, rightY, rightValid);
            return new VslmData(frameCount, labelIndex, monotonic, duration, trajectory);
        } catch (VslmFormatException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new VslmFormatException("VSLM payload is not parseable", exception);
        }
    }

    private JsonNode parseHeader(byte[] headerBytes) {
        try {
            JsonNode header = objectMapper.readTree(new String(headerBytes, StandardCharsets.UTF_8));
            if (header == null || !header.isObject()) {
                throw invalid("header must be a JSON object");
            }
            for (String field : REQUIRED_HEADER_FIELDS) {
                if (!header.has(field) || header.get(field).isNull()) {
                    throw invalid("header is missing required field " + field);
                }
            }
            return header;
        } catch (JsonProcessingException exception) {
            throw new VslmFormatException("header JSON is invalid", exception);
        }
    }

    private static void validateHeaderContract(JsonNode header) {
        if (!"vslm".equals(header.path("format").asText()) || header.path("version").asInt(-1) != 1) {
            throw invalid("header format or version is unsupported");
        }
        if (header.path("values_per_point").asInt(-1) != VALUES_PER_POINT) {
            throw invalid("values_per_point must equal 4");
        }
        JsonNode layout = header.path("point_layout");
        if (!layout.isArray() || layout.size() != 3
                || !layoutEntry(layout.get(0), "pose", 33)
                || !layoutEntry(layout.get(1), "left_hand", 21)
                || !layoutEntry(layout.get(2), "right_hand", 21)) {
            throw invalid("point_layout does not match VSLM v1");
        }
    }

    private static boolean layoutEntry(JsonNode entry, String name, int count) {
        return entry != null && entry.isArray() && entry.size() == 2
                && name.equals(entry.get(0).asText()) && entry.get(1).asInt(-1) == count;
    }

    private static void validatePayloadLength(int actualLength, int headerLength, int frameCount) {
        long expectedLength = Integer.BYTES + (long) headerLength
                + (long) frameCount * POINTS_PER_FRAME * VALUES_PER_POINT * Float.BYTES
                + (long) frameCount * Float.BYTES
                + (long) frameCount * 3;
        if (expectedLength != actualLength) {
            throw invalid("payload length does not match frame_count");
        }
    }

    private static OptionalDouble trajectoryScore(
            double[] timestamps,
            double[] leftX,
            double[] leftY,
            boolean[] leftValid,
            double[] rightX,
            double[] rightY,
            boolean[] rightValid) {
        double totalSpeed = 0d;
        int sampleCount = 0;
        for (int frame = 1; frame < timestamps.length; frame++) {
            double delta = timestamps[frame] - timestamps[frame - 1];
            if (!(delta > 0d) || !Double.isFinite(delta)) {
                continue;
            }
            if (leftValid[frame - 1] && leftValid[frame]) {
                totalSpeed += Math.hypot(
                        leftX[frame] - leftX[frame - 1], leftY[frame] - leftY[frame - 1]) / delta;
                sampleCount++;
            }
            if (rightValid[frame - 1] && rightValid[frame]) {
                totalSpeed += Math.hypot(
                        rightX[frame] - rightX[frame - 1], rightY[frame] - rightY[frame - 1]) / delta;
                sampleCount++;
            }
        }
        return sampleCount == 0 ? OptionalDouble.empty() : OptionalDouble.of(totalSpeed / sampleCount);
    }

    private static int requiredPositiveInt(JsonNode header, String field) {
        int value = requiredInt(header, field);
        if (value <= 0) {
            throw invalid(field + " must be positive");
        }
        return value;
    }

    private static int requiredNonNegativeInt(JsonNode header, String field) {
        int value = requiredInt(header, field);
        if (value < 0) {
            throw invalid(field + " must be non-negative");
        }
        return value;
    }

    private static int requiredInt(JsonNode header, String field) {
        JsonNode value = header.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw invalid(field + " must be an integer");
        }
        return value.asInt();
    }

    private static boolean binaryMask(int value) {
        return value == 0 || value == 1;
    }

    private static boolean finitePoint(double x, double y) {
        return Double.isFinite(x) && Double.isFinite(y);
    }

    private static VslmFormatException invalid(String message) {
        return new VslmFormatException(message);
    }
}
