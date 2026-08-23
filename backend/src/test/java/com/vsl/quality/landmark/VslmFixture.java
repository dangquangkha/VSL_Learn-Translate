package com.vsl.quality.landmark;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public final class VslmFixture {

    private static final int POINTS_PER_FRAME = 75;
    private static final int VALUES_PER_POINT = 4;
    private static final int LEFT_WRIST_POINT = 33;

    private VslmFixture() {
    }

    public static byte[] valid(float... timestamps) {
        try {
            byte[] header = header(timestamps.length);
            int landmarkBytes = timestamps.length * POINTS_PER_FRAME * VALUES_PER_POINT * Float.BYTES;
            int timestampBytes = timestamps.length * Float.BYTES;
            int maskBytes = timestamps.length * 3;
            ByteBuffer buffer = ByteBuffer.allocate(
                    Integer.BYTES + header.length + landmarkBytes + timestampBytes + maskBytes)
                    .order(ByteOrder.LITTLE_ENDIAN);

            buffer.putInt(header.length);
            buffer.put(header);
            for (int frame = 0; frame < timestamps.length; frame++) {
                for (int point = 0; point < POINTS_PER_FRAME; point++) {
                    float x = point == LEFT_WRIST_POINT ? frame : 0f;
                    buffer.putFloat(x);
                    buffer.putFloat(0f);
                    buffer.putFloat(0f);
                    buffer.putFloat(1f);
                }
            }
            for (float timestamp : timestamps) {
                buffer.putFloat(timestamp);
            }
            for (int frame = 0; frame < timestamps.length; frame++) {
                buffer.put((byte) 1); // pose
                buffer.put((byte) 1); // left hand
                buffer.put((byte) 0); // right hand
            }
            return buffer.array();
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static byte[] header(int frameCount) throws JsonProcessingException {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode header = mapper.createObjectNode();
        header.put("format", "vslm");
        header.put("version", 1);
        header.put("participant_code", "P05");
        header.put("sign_code", "xin_chao");
        header.put("label_index", 7);
        header.put("frame_count", frameCount);
        ArrayNode layout = header.putArray("point_layout");
        layout.addArray().add("pose").add(33);
        layout.addArray().add("left_hand").add(21);
        layout.addArray().add("right_hand").add(21);
        header.put("values_per_point", VALUES_PER_POINT);
        header.put("duration_ms", Math.max(0, frameCount - 1) * 1000);
        header.put("fps_avg", 30.0);
        header.put("video_width", 640);
        header.put("video_height", 360);
        header.put("recorded_at", "2026-08-23T00:00:00Z");
        header.put("recorder_version", "test-1");
        return mapper.writeValueAsString(header).getBytes(StandardCharsets.UTF_8);
    }
}
