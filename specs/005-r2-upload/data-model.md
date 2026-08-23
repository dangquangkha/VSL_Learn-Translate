# Data Model & Schema Specification: R2 Presigned Upload

**Feature**: 005-r2-upload  
**Date**: 2026-08-18  

## 1. DTO Schemas

### `UploadUrlRequest`
```json
{
  "uploadId": null,
  "sessionId": 456,
  "participantCode": "P05",
  "signId": 12,
  "fileType": "video/webm",
  "target": "VIDEO"
}
```

- **Constraints**:
  - Header `X-Participant-Capability`: token 256-bit trả một lần lúc đăng ký participant; backend chỉ lưu SHA-256
  - `uploadId`: bỏ trống ở target đầu tiên; dùng UUID backend trả về cho target còn lại
  - `sessionId`, `signId`: NON-NULL, session ACTIVE thuộc participant và sign tồn tại
  - `participantCode`: NON-NULL, matches pattern `^P\d+$`
  - `fileType`: Allowed values `video/webm`, `video/mp4`, `application/octet-stream`
  - `target`: Enum `VIDEO`, `LANDMARK`

---

### `UploadUrlResponse`
```json
{
  "uploadId": "45d8ee4d-0c71-48c0-9db3-20863f4a4b2f",
  "uploadUrl": "https://<account_id>.r2.cloudflarestorage.com/vsl-data/clips/P05/clip_789.webm?X-Amz-Algorithm=AWS4-HMAC-SHA256&...",
  "r2Key": "clips/P05/clip_789.webm",
  "expiresInSeconds": 900,
  "requiredHeaders": {
    "Content-Type": "video/webm",
    "If-None-Match": "*"
  }
}
```

---

## 2. R2 Object Key Pattern Rules

| Target Type | Path Format | Example Key |
|---|---|---|
| Video Clip | `clips/{participant_code}/{upload_id}.webm` | `clips/P05/45d8ee4d-....webm` |
| Binary Landmark | `landmarks/{participant_code}/{upload_id}.bin` | `landmarks/P05/45d8ee4d-....bin` |
| Reference Sign | `reference/signs/{sign_id}.mp4` | `reference/signs/sign_12.mp4` |
| Reference Phrase | `reference/phrases/{phrase_id}.mp4` | `reference/phrases/phrase_03.mp4` |
