# Thư mục này chứa file ONNX model
# - vsl_model.onnx  ← bản sao của models/vsl_classifier_dummy_v2.onnx (dummy weights, đúng shape)
# Model được nạp qua Web Worker, không bao giờ gửi lên server

# SHAPE CONTRACT — hợp đồng ONNX 3 tensor (FR-008-P07)
# Nguồn sự thật: ai_pipeline/models/vsl_classifier_v2.py + ai_pipeline/export/export_onnx.py
#   Input:  "landmarks"  — float32 [1, 60, 75, 4]
#   Input:  "mask"       — float32 [1, 60, 3]
#   Input:  "timestamps" — float32 [1, 60]
#   Output: "logits"     — float32 [1, 51] (worker áp softmax trước khi trả về, thành xác suất)
#   Metadata: label_hash = SHA256 của shared/labels.json codes

# Để test local khi chưa có file ONNX thật:
# ai_pipeline sinh: py -3 -m ai_pipeline.export.export_onnx
# Sau đó: cp models/vsl_classifier_dummy_v2.onnx frontend/public/models/vsl_model.onnx
