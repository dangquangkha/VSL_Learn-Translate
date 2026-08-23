# OpenAPI Contract: Collection Presigned Upload API

**Feature**: 005-r2-upload  
**Base Path**: `/api/collection`  

---

## Endpoints

### `POST /api/collection/clips/upload-url`
- **Summary**: Request S3 Presigned PUT URL for direct browser R2 upload.
- **Headers**: `Authorization: Bearer ...`; `X-Participant-Capability` (required, returned once by participant registration).
- **Request Body**: `UploadUrlRequest`
- **Responses**:
  - `200 OK`: Returns `uploadId`, `uploadUrl`, `r2Key`, remaining TTL and exact `requiredHeaders`.
  - `400 Bad Request`: Invalid/expired/consumed pair, inactive or cross-participant session, invalid sign, duplicate target, or mismatched intent.
  - `401 Unauthorized`: Unauthenticated request.
  - `403 Forbidden`: Invalid participant capability.
  - `500 Internal Server Error`: S3Presigner signing error.

The first target omits `uploadId`; the second target MUST reuse the returned UUID. Direct PUT MUST send every `requiredHeaders` entry. The signed `If-None-Match: *` makes each object key write-once.

---

### `GET /api/admin/clips/{clipId}/view-url` (ADMIN Only)
- **Summary**: Generate Presigned GET URL for viewing private clip in review queue.
- **Responses**:
  - `200 OK`: `{ "viewUrl": "https://...", "expiresInSeconds": 900 }`
  - `403 Forbidden`: Non-ADMIN access attempt.
