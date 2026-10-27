# koc-service

Hồ sơ KOC (influencer), tài khoản mạng xã hội + OAuth TikTok, KYC CCCD, hồ sơ thuế
và invitation cho nền tảng AI-Powered Influencer Marketing — Spring Boot 3.5.3 ·
JDK 21 · PostgreSQL · hexagonal 4 module.

> ✅ **A5 sample-delivery — ĐÃ XOÁ (Phase 4)**: code + bảng `sample_deliveries`
> đã bị xoá (changeset 009), không còn endpoint nào trả 410. Toàn bộ luồng nằm ở
> **content-service (8090)**. Bảng map successor (lịch sử):
>
> | koc (đã xoá) | content-service (thay thế) |
> |---|---|
> | `POST /api/v1/sample-deliveries` | `POST /api/v1/sample-shipments` |
> | `PUT /{id}/receive` | `PUT /api/v1/sample-shipments/{id}/deliver` |
> | `POST /{id}/draft` | `POST /api/v1/content-drafts` |
> | `PUT /{id}/draft/review` | `PUT /api/v1/content-drafts/{id}/review` |
> | `POST /{id}/report-post` | `POST /api/v1/published-posts` → `POST /{id}/confirm-publish` |
> | `GET /mine` | `GET /api/v1/sample-shipments/mine` |
> | `GET /business`, `GET /` | `GET /api/v1/sample-shipments` |
>
> Deadline/đếm bài/BREACHED là `publishing_obligations` trên content-service
> (`GET /api/v1/obligations/mine`).

> **Invitation là MOCK in-memory** (chưa có DB) — chờ campaign-service hoàn thiện
> (theo ERD Data Dictionary, FR-06).

## Kiến trúc: Hexagonal, multi-module Gradle

```
apps  ──► api   ──► core
  │                  ▲
  └─────► infra ─────┘
```

| Module  | Vai trò | Nội dung |
|---------|---------|----------|
| `core`  | Domain + application | `KocProfile`, `SocialAccount`, `TaxProfile`; use case (`port.in`), port outbound (`port.out`), `KocProfileManagementService`, `SocialOAuthService`, `ReverifyService`, `TaxProfileManagementService`, `KycFacadeService`. **Pure Java** — không phụ thuộc framework |
| `api`   | Inbound adapter | 8 REST controllers, DTO, `GlobalExceptionHandler` (ProblemDetail), `SecurityConfig` (resource server JWKS + RBAC) |
| `infra` | Outbound adapter | JPA/PostgreSQL, Liquibase changelog 001–009 (007–008 tạo bảng sample_deliveries, **009 đã drop** — A5 chuyển sang content-service), OAuth TikTok (`TikTokOAuthClient`, `OAuthStateService`), mã hóa token/CCCD (`AesTokenCipher`, `AesPiiCipher`), gọi kyc-service (`KycServiceAdapter`) |
| `apps`  | Bootstrap | `KocServiceApplication`, wiring bean (`UseCaseConfig`), scheduler (`ReverifyScheduler`, `InvitationExpiryScheduler`, `TaxPiiBackfillRunner`), `application.yml` |

`api` và `infra` không thấy nhau; chiều phụ thuộc được Gradle ép ở compile-time.

## API

| Method | Path | Quyền |
|--------|------|-------|
| POST | `/api/v1/koc-profiles` | KOC, ADMIN — tạo hồ sơ |
| GET | `/api/v1/koc-profiles/mine` | KOC, ADMIN |
| PUT | `/api/v1/koc-profiles/mine` | KOC, ADMIN |
| GET | `/api/v1/koc-profiles/{id}` | BUSINESS, ADMIN |
| GET | `/api/v1/koc-profiles/search` | BUSINESS, ADMIN — tìm KOC |
| DELETE | `/api/v1/koc-profiles/{id}` | ADMIN |
| POST | `/api/v1/koc-profiles/kyc/verify` | KOC, ADMIN — upload CCCD + selfie (multipart, qua kyc-service/Didit) |
| GET | `/api/v1/koc-profiles/kyc` | KOC, ADMIN — trạng thái KYC |
| POST | `/api/v1/social-accounts` | KOC, ADMIN — thêm tài khoản MXH |
| GET | `/api/v1/social-accounts/mine` | KOC, ADMIN |
| PUT | `/api/v1/social-accounts/{id}` | KOC, ADMIN |
| DELETE | `/api/v1/social-accounts/{id}` | KOC, ADMIN |
| PATCH | `/api/v1/social-accounts/{id}/verify` | ADMIN |
| POST | `/api/v1/social-accounts/{id}/reverify` | ADMIN — gọi lại OAuth lấy số liệu thật |
| GET | `/api/v1/social-accounts/oauth/{id}/authorize` | KOC — redirect sang TikTok |
| GET | `/api/v1/social-accounts/oauth/callback` | public — TikTok redirect về |
| POST | `/api/v1/invitations` | BUSINESS, ADMIN — gửi lời mời (MOCK, FR-06) |
| GET | `/api/v1/invitations` | KOC, ADMIN |
| GET | `/api/v1/invitations/business` | BUSINESS, ADMIN |
| GET | `/api/v1/invitations/{id}` | KOC, ADMIN |
| PUT | `/api/v1/invitations/{id}/confirm-knowledge` | KOC, ADMIN |
| PUT | `/api/v1/invitations/{id}/accept` · `/reject` | KOC, ADMIN |
| PUT | `/api/v1/invitations/{id}/cancel` | BUSINESS, ADMIN |
| PUT | `/api/v1/tax-profiles/mine` | KOC, ADMIN |
| GET | `/api/v1/tax-profiles/mine` | KOC, ADMIN — CCCD trả về dạng mask `0792****78` |
| GET | `/api/v1/tax-profiles/koc/{kocId}` | ADMIN |
| GET | `/api/v1/internal/koc-profiles/by-user-id/{userId}` | secret header |
| GET | `/api/v1/internal/koc-profiles/{id}/kyc-status` · `/tax-id-hash` | secret header |

Swagger UI: `/swagger-ui.html`. Health: `/actuator/health`.

**JWT (RS256)** verify qua JWKS của identity-service; claim `role`
(`admin|moderator|business|koc`). Endpoint `/api/v1/internal/**` **không dùng JWT** —
gate bằng header `X-Internal-Secret` = secret riêng của koc (`KOC_INTERNAL_SECRET`,
thiếu là fail-fast); khi koc **gọi ra** kyc thì gửi secret của kyc
(`KYC_INTERNAL_SECRET`).

## Cron & job nền

| Job | Mặc định | Đổi qua env |
|---|---|---|
| `ReverifyScheduler` — re-verify OAuth, chống follow ảo (A4) | 6h/lần | `OAUTH_REVERIFY_CRON` |
| `InvitationExpiryScheduler` — đóng invitation quá hạn | 6h/lần | — |
| `TaxPiiBackfillRunner` — mã hóa CCCD plaintext cũ lúc migrate (A7) | 1 lần khi khởi động | idempotent, bỏ qua nếu cột cũ đã drop |

> A5 sample-delivery **đã chuyển hẳn sang content-service**
> (`sample-shipments` + `publishing-obligations` + `ObligationBreachScheduler`);
> bảng `sample_deliveries` drop bởi changeset 009, endpoint cũ trả 410 trong bản
> deprecation trước Phase 4.

## Biến môi trường

Xem `.env.example` (copy thành `.env` — nằm ngoài git). Quan trọng:

- `SPRING_DATASOURCE_PASSWORD` — mặc định dev `influencer123`; **bắt buộc set ở prod**.
- `KOC_INTERNAL_SECRET` — secret RIENG của koc, verify `/api/v1/internal/**` (≥16 ký tự).
- `KYC_INTERNAL_SECRET` — secret CỦA kyc, `KycServiceAdapter` gửi khi gọi kyc-service.
- `KYC_DOCUMENT_HMAC_KEY` — HMAC hash CCCD khai báo (tax) đối chiếu CCCD đã verify.
- `KYC_BASE_URL` — kyc-service (mặc định `http://localhost:8088`).
- `TIKTOK_CLIENT_KEY` / `TIKTOK_CLIENT_SECRET` / `TIKTOK_REDIRECT_URI` — app OAuth TikTok.
- `OAUTH_TOKEN_KEY` — mã hóa token OAuth (A4). **Prod bắt buộc set** (chuỗi tự chọn, SHA-256 → key AES-256).
- `PII_ENCRYPTION_KEY` — mã hóa số CCCD (A7). **Prod bắt buộc set**.
- `OAUTH_REVERIFY_CRON` — đổi tần suất cron.
- `JWK_SET_URI`, `CORS_ALLOWED_ORIGINS` — JWKS identity + CORS.
- `SPRING_DATA_REDIS_*`, `SPRING_RABBITMQ_*` — starter khai báo trong apps (code chưa dùng; health indicator đã tắt).

## Build & chạy

```bash
./gradlew build                            # compile + test
./gradlew :apps:bootRun                    # chạy dev
java -jar apps/build/libs/koc-service.jar  # hoặc start-koc.bat (ngoài repo)
```

- **Liquibase** tự chạy khi khởi động (`db/changelog`, changeset 001–009 — 009 drop `sample_deliveries`).
- JWKS verify token từ `identity-service` (`/.well-known/jwks.json`).

## Kiểm thử

```bash
./gradlew test
```

e2e (ngoài repo, temp, **trước migrate**): sample-delivery **24/24 PASS** — luồng 7→11 đầy đủ:
create → receive → nộp nháp → duyệt `CHANGES_REQUESTED`/`APPROVED` → report →
FULFILLED; chặn report khi chưa duyệt, duyệt nhầm lô 404, KOC review 403,
decision sai 400, duplicate URL 400; BREACHED cả `IN_PROGRESS` và
`DRAFT_SUBMITTED` (backdate UTC + cron 1 phút). Flow A5 giờ nằm ở content-service.

## Ghi chú thiết kế

- **A1 — follower chỉ qua OAuth:** `followerCount`/`engagement` không cho nhập tay,
  chỉ ghi khi tài khoản kết nối qua OAuth TikTok (hoặc re-verify).
- **A3 — chống khai gian CCCD:** CCCD khai báo lưu hash HMAC, đối chiếu với CCCD đã
  verify (Didit qua kyc-service) — không lưu plaintext.
- **A4 — chống follow ảo sau khi kết nối:** access/refresh token OAuth mã hóa AES
  (DB chỉ ciphertext); `ReverifyScheduler` 6h/lần gọi lại OAuth — KOC gỡ follow
  thì hệ thống tự phát hiện.
- **A7 — mã hóa CCCD:** cột `id_number` plaintext đã DROP; chỉ còn
  `id_number_encrypted` (AES-256-GCM, key SHA-256 của `PII_ENCRYPTION_KEY`);
  API trả mask `0792****78`; `TaxPiiBackfillRunner` mã hóa dữ liệu cũ lúc migrate.
- **A5 — sample delivery:** đã chuyển hẳn sang **content-service**
  (`/api/v1/sample-shipments` + `/content-drafts` + `/published-posts` +
  `/obligations`); bảng `sample_deliveries` drop ở changeset 009, 14 file code
  A5 xóa. Trạng thái chuẩn (đồng bộ ERD, lưu uppercase):
  `draft_status` = `SUBMITTED | REVISION_REQUESTED | APPROVED`,
  `shipment_status` = `PENDING | SHIPPED | DELIVERED`,
  `obligation_status` = `OPEN | FULFILLED | BREACHED` — xem
  `tong-hop-service.md` (mục A5 / chuẩn enum).
- **Invitation là MOCK in-memory** (`ConcurrentHashMap`) — mất khi restart; sẽ
  chuyển sang DB/event cùng campaign-service.
- **Git:** commit trên `feature/workflow` trước, gộp sang `main` khi ổn định.
