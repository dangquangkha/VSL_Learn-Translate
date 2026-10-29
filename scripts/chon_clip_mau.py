"""Chọn clip .vslm đại diện cho mỗi ký hiệu và chép sang frontend/public/reference/.

Dùng cho chế độ Học (spec 008 §5.6): màn chi tiết ký hiệu phát lại khung xương
từ một clip mẫu thay vì video mp4 — sạch bản quyền, chạy được offline.

Quy tắc chọn: trong các clip của một ký hiệu, lấy clip có frame_count gần
TRUNG VỊ nhất. Hoà thì lấy recorded_at sớm nhất. Trung vị chứ không phải dài
nhất, vì clip dài bất thường thường là người quay lóng ngóng chứ không phải
mẫu đẹp.

Chạy:  py -3 scripts/chon_clip_mau.py
"""

from __future__ import annotations

import json
import shutil
import struct
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
THU_MUC_NGUON = REPO / "data" / "raw"
THU_MUC_DICH = REPO / "frontend" / "public" / "reference"

# Sáu ký hiệu QIPEDC đã có clip. Bốn ký hiệu còn lại trong phạm vi
# (them, buc_minh, nuoc_viet_nam, nguoi_nuoc_ngoai) chưa quay — spec 008 L-008-3.
MA_CAN_CHON = ["chao", "xin_loi", "tam_biet", "bo", "me", "mu_chu"]


def doc_header(duong_dan: Path) -> dict | None:
    """Đọc phần header JSON của file .vslm.

    Bố cục: [uint32 LE headerLen][header JSON UTF-8][... dữ liệu nhị phân].
    Trả về None nếu file hỏng hoặc không phải .vslm.
    """
    try:
        with duong_dan.open("rb") as f:
            raw_len = f.read(4)
            if len(raw_len) < 4:
                return None
            (header_len,) = struct.unpack("<I", raw_len)
            if not 0 < header_len < 100_000:
                return None
            header = json.loads(f.read(header_len).decode("utf-8"))
        return header if header.get("format") == "vslm" else None
    except (OSError, ValueError, UnicodeDecodeError):
        return None


def chon_dai_dien(ung_vien: list[tuple[Path, dict]]) -> tuple[Path, dict]:
    """Lấy clip có frame_count gần trung vị nhất; hoà thì recorded_at sớm nhất."""
    so_khung = sorted(h.get("frame_count", 0) for _, h in ung_vien)
    giua = len(so_khung) // 2
    trung_vi = (
        so_khung[giua]
        if len(so_khung) % 2 == 1
        else (so_khung[giua - 1] + so_khung[giua]) / 2
    )
    return min(
        ung_vien,
        key=lambda cv: (
            abs(cv[1].get("frame_count", 0) - trung_vi),
            cv[1].get("recorded_at", ""),
        ),
    )


def main() -> int:
    if not THU_MUC_NGUON.is_dir():
        print(f"Không thấy thư mục nguồn: {THU_MUC_NGUON}", file=sys.stderr)
        return 1

    theo_ma: dict[str, list[tuple[Path, dict]]] = {ma: [] for ma in MA_CAN_CHON}
    for duong_dan in THU_MUC_NGUON.rglob("*.vslm"):
        header = doc_header(duong_dan)
        if header is None:
            continue
        ma = header.get("sign_code")
        if ma in theo_ma:
            theo_ma[ma].append((duong_dan, header))

    THU_MUC_DICH.mkdir(parents=True, exist_ok=True)

    print(f"{'ký hiệu':<18}{'số clip':>8}{'khung':>7}  nguồn")
    print("-" * 78)

    thieu: list[str] = []
    for ma in MA_CAN_CHON:
        ung_vien = theo_ma[ma]
        if not ung_vien:
            thieu.append(ma)
            print(f"{ma:<18}{0:>8}{'-':>7}  KHÔNG TÌM THẤY CLIP NÀO")
            continue

        duong_dan, header = chon_dai_dien(ung_vien)
        dich = THU_MUC_DICH / f"{ma}.vslm"
        shutil.copyfile(duong_dan, dich)
        print(
            f"{ma:<18}{len(ung_vien):>8}{header.get('frame_count', 0):>7}  "
            f"{duong_dan.relative_to(REPO)}"
        )

    if thieu:
        print(f"\nThiếu clip cho: {', '.join(thieu)}", file=sys.stderr)
        return 1

    print(f"\nĐã chép {len(MA_CAN_CHON)} clip vào {THU_MUC_DICH.relative_to(REPO)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
