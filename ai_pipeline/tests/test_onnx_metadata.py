"""Metadata của file ONNX ĐANG ĐƯỢC PHỤC VỤ cho trình duyệt.

Bản trước nhắm interface CŨ một tensor `raw_landmarks [B, T, 333]`, đã bị loại
bỏ ở `specs/010-p1-foundation/spec.md` §2.1, nên bị `@pytest.mark.skip`. Nay
viết lại cho interface 3 tensor — đây là phần metadata của P1-10.

Khác biệt so với `test_dummy_onnx_v2.py::test_onnx_metadata`: test kia kiểm file
do chính nó vừa export ra trong fixture tạm, tức chỉ chứng minh "exporter làm
đúng". Test này kiểm đúng file mà ứng dụng thật sự nạp
(`frontend/public/models/vsl_model.onnx`) — thứ có thể trôi khỏi exporter mà
không ai thấy, vì nó là bản sao thủ công.
"""

from __future__ import annotations

import pathlib

import onnx
import pytest

from ai_pipeline.utils.label_hash import get_labels_count, get_labels_sha256

GOC = pathlib.Path(__file__).resolve().parents[2]
DUONG_PHUC_VU = GOC / "frontend" / "public" / "models" / "vsl_model.onnx"


@pytest.fixture(scope="module")
def metadata_phuc_vu() -> dict[str, str]:
    if not DUONG_PHUC_VU.exists():
        pytest.fail(
            f"Thieu {DUONG_PHUC_VU}. Frontend se nap 404 va chi bao loi luc chay."
        )
    return {p.key: p.value for p in onnx.load(str(DUONG_PHUC_VU)).metadata_props}


# EARS[P1-10] — label_hash phải khớp shared/labels.json
def test_label_hash_khop_bo_nhan(metadata_phuc_vu):
    """Model train trên bộ nhãn khác sẽ khiến app hiện sai từ tiếng Việt.

    Đây là loại lỗi im lặng tệ nhất: không exception, không log, chỉ là dự đoán
    đúng nhưng hiển thị sai chữ.
    """
    assert "label_hash" in metadata_phuc_vu, "Thieu label_hash trong metadata"
    assert metadata_phuc_vu["label_hash"] == get_labels_sha256(), (
        "label_hash cua model khac shared/labels.json. Model dang duoc phuc vu "
        "khong cung bo nhan voi frontend."
    )


def test_hop_dong_3_tensor_ghi_dung_trong_metadata(metadata_phuc_vu):
    assert metadata_phuc_vu.get("interface_version") == "3tensor-v1"
    assert int(metadata_phuc_vu["input_frames"]) == 60
    assert int(metadata_phuc_vu["num_points"]) == 75
    assert int(metadata_phuc_vu["values_per_point"]) == 4
    assert int(metadata_phuc_vu["num_classes"]) == get_labels_count()


def test_tien_xu_ly_nam_trong_graph(metadata_phuc_vu):
    """Zero Training/Serving Skew: JS KHÔNG được tự dựng đặc trưng.

    Nếu trường này biến mất, nhiều khả năng ai đó vừa export lại theo interface
    cũ — đúng vi phạm mà spec 010 §2.1 vừa gỡ bỏ.
    """
    assert metadata_phuc_vu.get("preprocessing", "").startswith("in-graph:"), (
        "Metadata khong con khai bao tien xu ly trong graph"
    )
