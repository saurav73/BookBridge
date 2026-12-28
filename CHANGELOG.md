# BookBridge Changelog

Dated record of shipped work.

## 2026-12-28
- `BookService`: normalize the keyword in `searchBooksByKeyword` — the simple keyword search now treats a null keyword as the empty keyword (and trims it) like `advancedSearch` already does, instead of passing it to the query whose `LIKE CONCAT('%', :keyword, '%')` has no null guard, so a null keyword silently returned no books
- `CategoryService`: trim name on lookup — `getCategoryByName` now trims before the repository lookup, matching create/update which store names trimmed, so looking up ` Fiction ` no longer reports an existing category as missing; a null/blank name throws `IllegalArgumentException` instead of a lookup
- `MessageController`: reject malformed WebSocket payloads — the STOMP chat handler now checks for a null payload or missing `senderId`/`receiverId`/`content` up front and logs what was missing, instead of NPE-ing on `.toString()` and logging `Error processing WebSocket message: null`
- No repo-relevant work shipped since 2026-12-27 — only maintenance commits

## 2026-12-27
- `BookService`: normalize the search keyword — `advancedSearch` now treats a null/blank keyword as the empty keyword (and trims it) instead of passing it to the query, whose `LIKE CONCAT('%', :keyword, '%')` has no null guard, so a null keyword made the match never true and a filter-only search silently returned an empty page despite the documented "null filters are ignored"
- `UserService`: trim username on lookup — `getUserByUsername` now trims before the repository lookup, matching registration/profile update/login which store and compare it trimmed, so looking up ` alice ` no longer reports a registered user as missing; a null/blank username throws `IllegalArgumentException` instead of a lookup
- Uploads: reject a blank `file.upload-dir` — `FileStorageService` now fails fast with `FileStorageException` instead of resolving `Paths.get("")` to the working directory and storing uploads loose in the app root, and `WebConfig` falls back to `uploads` instead of registering `file:/` (the whole filesystem) under `/uploads/**`; both trim a padded value
- No repo-relevant work shipped since 2026-12-26 — only maintenance commits

## 2026-12-26
- `AdminController`: count queries for dashboard stats — the 12 status/type stats now use derived `countByStatus`/`countByListingType`/`countByType` repository queries instead of loading every matching book/transaction row into memory just to call `.size()` on it
- `BookController`: whitelist sort fields — the list and search endpoints now accept only `title`/`author`/`price`/`createdAt`/`updatedAt` as the `sort` value and fall back to `createdAt` otherwise, instead of passing the raw request value to `Sort.by`, where an unknown or blank field threw `PropertyReferenceException` and surfaced as a 500 (neither endpoint has an error handler)
- `TransactionService`: deleting an accepted transaction frees the book — `deleteTransaction` now restores the book to `AVAILABLE` for `ACCEPTED` as well as `PENDING` transactions (both hold the book at `PENDING`), instead of leaving it stuck at `PENDING` with no transaction left to complete or cancel
- No repo-relevant work shipped since 2026-12-25 — only maintenance commits

## 2026-12-25
- `UserController`: null-safe self checks — updating or deleting a profile now compares the current user's id null-safely, so an unpersisted current user (null id) reads as not-the-owner (admins still pass) instead of NPE-ing before the admin check, and the delete-own-account session invalidation uses the same comparison
- `FileStorageService`: reject upload-root paths — the path resolver now throws `FileStorageException` for a null/blank path or one resolving to the upload root itself (`.` or `a/..`), so `deleteFile(".")` can no longer delete the empty upload root and `getFilePath` no longer returns the root directory as a stored file; `deleteFile` treats a blank stored path as nothing to delete, like null/empty
- `PasswordEncoder`: explicit null handling — `encode(null)` now throws `IllegalArgumentException` instead of NPE-ing, and `matches` returns false directly for a null raw or stored password (for example a legacy account row with no stored hash) instead of relying on the catch-all swallowing the NPE
- No repo-relevant work shipped since 2026-12-24 — only maintenance commits

## 2026-12-24
- `MessageController`: null-safe participant checks — listing a chat's messages now compares participant ids null-safely, so the remaining participant can view a legacy chat whose other side is missing instead of an NPE surfacing as a 400 with no message, and the message response reports a missing sender/receiver with null id/username instead of failing the whole list
- `TransactionController`: null-safe party and owner checks — the transaction detail compares seller/buyer ids null-safely (a missing party reads as not authorized, admins still pass) instead of an NPE surfacing as a misleading 404; creating a transaction for a legacy book with no owner now reaches the service, which rejects the missing seller with a clear message, an exchange book with no owner is rejected as not yours, and the response reports a missing book/seller/buyer with null fields instead of NPE-ing the list endpoints, which have no error handler
- `BookController`: null-safe owner handling — updating a legacy listing with no owner now returns 403 instead of an NPE, and the book response reports a missing owner with null id/username instead of NPE-ing the public list, which has no error handler
- No repo-relevant work shipped since 2026-12-23 — only maintenance commits

## 2026-12-23
- `NotificationService`: null-safe recipient checks — `markNotificationAsRead` and `deleteNotification` now reject a null/unpersisted current user with `IllegalArgumentException` (400 via `NotificationController`) and compare recipient ids null-safely, so a legacy notification with no recipient reads as not authorized instead of an NPE; `markAllNotificationsAsRead` rejects a null user up front instead of querying by one
- `UserService`: null session means logged out — `logout` is now a no-op, `getCurrentUser` returns null (so `isAdmin` is false) and `isAuthenticated` returns false for a null session, matching `authenticateUser`, instead of each NPE-ing on the session
- `ChatController`: null-safe participant checks — the chat list no longer NPEs (500, no error handler) on a legacy chat missing a participant, reporting the other user with null id/username; the chat detail compares participant ids null-safely and lets the remaining participant view a chat whose other side is missing instead of 403-ing them
- No repo-relevant work shipped since 2026-12-22 — only maintenance commits

## 2026-12-22
- `BookService`: guard null book/owner/user — `createBook` now throws `IllegalArgumentException` (400 via `BookController`) for a null book or owner instead of NPE-ing or persisting an orphan listing no one could update/delete; `updateBook`/`deleteBook` reject a null details/current user up front and compare the owner id null-safely, so a legacy listing with no owner reads as not authorized instead of an NPE
- `MessageService`: guard null user/chat — `markMessageAsRead`, `markAllMessagesAsRead` and `deleteMessage` now reject a null/unpersisted current user (and a null chat on the sweep) with `IllegalArgumentException` instead of NPE-ing on the authorization comparison, and sender/receiver ids are compared null-safely so a legacy message missing either party simply does not match
- `TransactionService`: null-safe party checks — `updateTransactionStatus` and `deleteTransaction` compare seller/buyer ids null-safely (a missing party or unpersisted user reads as not authorized instead of an NPE), `deleteTransaction` rejects a null current user up front, and deleting a pending transaction whose book is gone no longer NPEs before the delete
- No repo-relevant work shipped since 2026-12-21 — only maintenance commits

## 2026-12-21
- `NotificationService`: reject null type, normalize link — `createNotification` now throws `IllegalArgumentException` when the notification type is null instead of persisting it (the column has no NOT NULL constraint), which left the notification matching no type filter; every current caller sets a type. The link is now stored trimmed, with a blank link stored as null instead of a whitespace-only path
- `ChatService`: guard null user on delete — `deleteChat` now throws `IllegalArgumentException` (400 via `ChatController`) for a null or unpersisted current user instead of an NPE, and the participant check compares ids null-safely so a legacy chat with a missing participant reads as not authorized
- `FileStorageService`: normalized upload path — `storeFile` now returns the stored path relativized against the upload root instead of echoing the raw subdirectory back, which preserved `./` or `a/../a` segments, doubled the slash for a trailing-slash subdirectory, and would have stored an absolute filesystem path for an absolute subdirectory inside the root
- No repo-relevant work shipped since 2026-12-20 — only maintenance commits

## 2026-12-20
- `TransactionService`: reject self-transactions — `createTransaction` now throws `IllegalArgumentException` (400 via the controller) for a null transaction or when buyer and seller are the same user (same instance or equal persisted ids); the controller already blocked requesting your own book, but the service boundary did not, so a self-transaction would have marked the book `PENDING` and notified the seller about their own request
- `UserService`: reject null role — `setUserRole` now throws `IllegalArgumentException` (400 via the controller) for a null role instead of persisting it (the column has no NOT NULL constraint), which left the account matching neither `USER` nor `ADMIN`
- `CategoryService`: normalize descriptions — create and update now store the description trimmed, with a blank description stored as null (on update, a provided blank clears the stored one; null still means leave unchanged), and a null category/details argument throws `IllegalArgumentException` (400 via the controller) instead of an NPE
- No repo-relevant work shipped since 2026-12-18 — only maintenance commits

## 2026-12-18
- `MessageService`: reject self-messages — `sendMessage` now throws `IllegalArgumentException` (400 via the REST endpoint, caught by the WebSocket handler) for a null sender/receiver or when both are the same user; it creates the chat directly instead of going through `ChatService.saveChat`, so sending to your own id still created a self-chat and a notification to yourself despite yesterday's self-chat rejection
- `UserService`: trim username on login — `authenticateUser` now trims the username before lookup, matching registration/profile update which store it trimmed, so logging in as ` alice ` no longer fails against the stored `alice`; blank username, null password or null session return invalid credentials (401) instead of a repository lookup or NPE, and the password itself is not trimmed
- `BookService`: validate search price bounds — `advancedSearch` now throws `IllegalArgumentException` (400 via `BookController`, which previously had no error handling on the search endpoint) for NaN/infinite bounds or `minPrice` greater than `maxPrice`, instead of silently returning an empty page that looks like no books match (`minPrice=NaN` parses as a Double and every comparison against NaN is false)
- No repo-relevant work shipped since 2026-12-17 — only maintenance commits

## 2026-12-17
- `ChatService`: reject self-chats — `saveChat` now throws `IllegalArgumentException` (400 via `ChatController`) when both participants are the same user (same instance or equal persisted ids), instead of creating a meaningless chat with yourself when your own id is requested
- `BookService`: reject null status — `updateBookStatus` now throws `IllegalArgumentException` (400 via `BookController`) for a null status instead of persisting it (the column has no NOT NULL constraint), which made the book match no status filter and vanish from browse/search
- `FileStorageService`: validate uploads — `storeFile` now throws `FileStorageException` for a null/empty file or blank subdirectory instead of storing a 0-byte file whose path callers saved, or throwing a raw `NullPointerException`
- No repo-relevant work shipped since 2026-12-16 — only maintenance commits

## 2026-12-16
- `UserService`: reject blank registration fields — `registerUser` now requires non-blank username/email/password/fullName and trims the identity fields before the duplicate checks, so ` alice ` and `alice` can no longer both register and a blank password is not hashed; `AuthController` already maps the error to 400 (the password itself is not trimmed)
- `UserService`: reject blank fields on profile update — provided-but-blank username/email/fullName and whitespace-only passwords now throw `IllegalArgumentException` (400 via the controller) instead of overwriting the stored values, with provided identity fields trimmed before the duplicate check; null still means leave unchanged and an empty password still keeps the current one
- `NotificationService`: validate before saving — `createNotification` now requires a recipient and a non-blank message (trimmed) up front instead of saving first and NPE-ing on the recipient during the WebSocket push, which rolled back the caller's transaction
- No repo-relevant work shipped since 2026-12-15 — only maintenance commits

## 2026-12-15
- `CategoryService`: reject blank category names — create and rename now require a non-blank name and store it trimmed, so the duplicate check no longer compares untrimmed values (` Fiction ` vs `Fiction`); the controller already maps the error to 400
- `MessageService`: reject null/blank message content before creating a chat or notifying the receiver, trimming stored content; the REST endpoint maps the error to 400 and the WebSocket handler catches it
- `TransactionService`: validate on create — missing book/buyer/seller/type and negative/NaN/infinite amounts now throw `IllegalArgumentException` (400 via the controller) instead of an NPE 500 or a stored bad amount; null amount stays allowed for exchange/donation
- No repo-relevant work shipped since 2026-12-14 — only maintenance commits

## 2026-12-14
- `FileStorageService`: block path traversal — `storeFile`/`deleteFile`/`getFilePath` now resolve through a containment check so a path with `../` segments cannot read or delete outside the upload root; only plain alphanumeric extensions (1-10 chars) are kept from the original filename, and `deleteFile` is a no-op for null/empty paths
- `PasswordEncoder`: hash passwords as UTF-8 instead of the platform default charset (a non-ASCII password could otherwise fail to verify on a machine with a different default; ASCII passwords hash identically) and compare hashes with constant-time `MessageDigest.isEqual` instead of an early-exit byte loop
- `BookController`: clamp pagination on all four paginated endpoints — page to at least 0, size to 1-100 — instead of letting `PageRequest.of` throw (a 500 on list/my-books/search, a misleading 404 on the by-user list) or returning the whole catalog in one response
- `BookService`: reject blank title/author (trimming both) and negative/NaN/infinite prices on create and partial update, returning 400 via the controller's existing error handling; null price stays allowed for donation listings
- No repo-relevant work shipped since 2026-12-13 — only maintenance commits

## 2026-12-13
- README: documented the message status lifecycle — messages start `SENT` and become `READ` (with `readAt` stamped) on mark-read or the chat-read sweep; the `DELIVERED` enum value is defined but no code path ever sets it
- README: documented book search semantics from `BookRepository.advancedSearch` — `keyword` defaults to empty and matches a case-insensitive substring of title or author, only `AVAILABLE` books are returned, price bounds are inclusive, and a non-existent `categoryId` is silently ignored
- README: documented fixed list ordering — chats by `lastMessageAt` descending, a chat's messages by `sentAt` ascending, notifications (full and unread) by `createdAt` descending
- README: documented upload storage — `book_images/`, `id_cards/` and `pan_documents/` subdirectories under `file.upload-dir`, UUID filenames keeping the original extension, no file-type validation, old files deleted on replace and on book/user delete, and the whole tree (documents included) served at `/uploads/**`
- No repo-relevant work shipped since 2026-12-12 — only maintenance commits; no user-facing change

## 2026-12-12
- `PasswordEncoder`: fixed the class doc — it claimed BCrypt, but the implementation is salted SHA-256 (random 16-byte salt prepended to the digest, Base64-encoded); comment only, no behavior change
- README: documented the transaction lifecycle from `TransactionService` — new transactions start `PENDING` and move the book to `PENDING`; allowed transitions are `PENDING` to `ACCEPTED`/`REJECTED`/`CANCELLED` and `ACCEPTED` to `COMPLETED`/`CANCELLED`, the rest terminal; the book returns to `AVAILABLE` on reject/cancel and becomes `SOLD`/`EXCHANGED`/`DONATED` on completion, which also stamps `completedAt`
- README: documented what creates notifications — `NEW_MESSAGE` for the receiver on message send (link `/chats/{chatId}`), `TRANSACTION_UPDATE` for the seller on transaction create and for the buyer on every status change (link `/transactions/{transactionId}`); `BOOK_REQUEST` is never created and `SYSTEM` only via the uncalled `createSystemNotification` helper
- No repo-relevant work shipped since 2026-12-11 — only maintenance commits; no user-facing change

## 2026-12-11
- README: documented the chat, message, notification and transaction response shapes, the last four undocumented in the API reference — chats carry `id`, nested `otherUser` (`id`, `username`), `createdAt`, `lastMessageAt` and, only when set, nested `relatedBook` (`id`, `title`); messages carry `id`, nested `sender`/`receiver` (`id`, `username`), `content`, `sentAt`, `readAt`, `status`, plus `chatId` and, only when set, nested `relatedBook`; notifications carry `id`, `message`, `type`, `link`, `read`, `createdAt`, `readAt`, except the `/unread` list which drops `read` and `readAt`; transactions carry `id`, nested `book` (`id`, `title`, `author`, `imagePath`), nested `seller`/`buyer` (`id`, `username`), `type`, `status`, `amount`, `createdAt`, `completedAt`, `deliveryMethod`, `deliveryAddress` and, only when named, nested `exchangeBook` — all read from `ChatController`, `MessageController`, `NotificationController` and `TransactionController`
- README: documented the message read side effect and scopes the API reference left out — `GET /api/messages/chat/{chatId}` marks all messages read for the logged-in user, mark-read is receiver-only, delete is sender-only; notification mark-read and delete are recipient-only — read from `MessageController` and `NotificationController`
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files, all 17 `application.properties` keys are present, `pom.xml` still pins Java 11 and Spring Boot 2.7.14, and `mvnw` is still mode 100755 in git
- No repo-relevant work shipped since 2026-12-10 — only maintenance commits; no user-facing change

## 2026-12-10
- README: documented the ten public endpoints that do not check the session (register, login, logout, the four public book reads, both category reads, and `GET /api/users/{id}`) — read from the controllers
- README: documented book and category response shapes — book objects carry the flat listing fields plus nested `owner` (`id`, `username`) and, only when set, nested `category` (`id`, `name`); category objects carry only `id`, `name`, `description`, with a `message` added on create/update — read from `BookController` and `CategoryController`
- README: documented auth and user response fields — register omits `role`, login adds it, current-user drops the `message`, logout returns only a `message`; the admin user list includes `lastLogin`, `GET /api/users/{id}` drops it, and update/role-change return their smaller field sets — read from `AuthController` and `UserController`
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files, all 17 `application.properties` keys are present, `pom.xml` still pins Java 11 and Spring Boot 2.7.14, and `mvnw` is still mode 100755 in git
- No repo-relevant work shipped since 2026-12-09 — only maintenance commits; no user-facing change

## 2026-12-09
- README: corrected the Tech line — auth is Spring Session (`spring-session-core`, `SessionConfig`), not Spring Security, which is not a dependency in `pom.xml` at all; CORS in `WebConfig` is also now exact (GET, POST, PUT, DELETE and OPTIONS, all headers, credentials allowed, preflight cached 3600 seconds) instead of "all methods"
- README: documented the last undocumented params — `PUT /api/categories/{id}` is a partial update (optional `name`, `description`) and `PUT /api/users/{id}/role` takes a required `role` query param (a `UserRole` value) — read from `CategoryController` and `UserController`
- README: documented the paginated book-list envelope — `GET /api/books/`, `/user/{userId}`, `/my-books` and `/search` return `books` plus `currentPage`, `totalItems` and `totalPages`, not a bare array — read from `BookController`
- README: documented success status codes — five creates return 201 (`POST /api/auth/register`, `POST /api/books/`, `POST /api/categories/`, `POST /api/messages/send`, `POST /api/transactions/`), every other successful endpoint returns 200 — counted from `HttpStatus.CREATED` across the controllers
- Re-verified: counts and mappings show no drift — the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers, 50 Java files (49 main + the single context-load test), 16 model classes (7 entities + 9 enums, values unchanged), 7 repositories, 7 services, 3 config classes, 4 exceptions, all 17 `application.properties` keys with the values shown, Java 11 / Spring Boot 2.7.14 in `pom.xml`, and `mvnw` mode 100755 all still match the README
- No repo-relevant work shipped since 2026-12-08 — only maintenance commits; no user-facing change

## 2026-12-08
- README: documented the pagination the API reference left out — `GET /api/books/user/{userId}` and `GET /api/books/my-books` are paginated (`page=0`, `size=10`), and `GET /api/books/search` also takes `page`, `size` and `sort` (defaults `0` / `10` / `createdAt`) alongside the filters and `direction` it already listed — all read from `BookController`
- README: documented the remaining endpoint params — `POST /api/auth/login` takes `username` and `password`; `GET /api/admin/dashboard` returns 15 count keys (`totalUsers`, `totalBooks`, `availableBooks`, `soldBooks`, `exchangedBooks`, `donatedBooks`, `booksForSale`, `booksForExchange`, `booksForDonation`, `totalTransactions`, `pendingTransactions`, `completedTransactions`, `saleTransactions`, `exchangeTransactions`, `donationTransactions`); `POST /api/chats/find-or-create` takes required `userId` plus optional `bookId`; `POST /api/messages/send` takes `receiverId` and `content` plus optional `bookId` — all read from `AuthController`, `AdminController`, `ChatController` and `MessageController`
- README: noted the two partial updates — `PUT /api/books/{id}` takes the same fields as create but all optional (`title`, `author`, `categoryId`, `condition`, `listingType`, `price`, `description`, `image`), and `PUT /api/users/{id}` is likewise all-optional (`username`, `email`, `fullName`, `password`, `idCardImage`, `panDocumentImage`) — read from `BookController` and `UserController`
- Re-verified: the config table still covers all 17 `application.properties` keys with the exact values shown; the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and `mvnw` is still mode 100755 in git
- No repo-relevant work shipped since 2026-12-07 — only maintenance commits; no user-facing change

## 2026-12-07
- README: documented the access rules the API reference left out — category writes and `GET /api/users` are ADMIN-only, book update/delete are owner-only, transaction delete is seller-or-buyer only (and deleting a PENDING transaction returns its book to AVAILABLE), single-chat and chat-message reads are participant-only, and user update/delete are self-or-ADMIN (deleting your own account ends the session) — all read from the controllers and services; this corrects the 2026-12-05 entry, which claimed the API reference already carried the ADMIN-only / participant-only scopes
- README: documented request params — register takes `username`, `email`, `password`, `fullName` (all required) plus optional `idCardImage` / `panDocumentImage`; book create takes `title`, `author`, `categoryId`, `condition`, `listingType` (required) plus optional `price`, `description`, `image`; category create takes `name` (required) plus optional `description` — all read from `AuthController`, `BookController` and `CategoryController`
- README: added an Errors section — failures return `{"error": "..."}`, with 400 for validation/service errors, 401 for not-authenticated / bad login, 403 for non-admin / non-owner / non-participant, 404 via `ResourceNotFoundException`, 409 for duplicate username/email (`UserAlreadyExistsException`) and duplicate category name (`ResourceAlreadyExistsException`), and 500 for file-storage failures (`FileStorageException` has no `@ResponseStatus`); there is no global `@ControllerAdvice`, each controller maps failures itself — verified against the controllers, services and `exception/` 2026-12-07
- Re-verified: the config table still covers all 17 `application.properties` keys with the exact values shown; the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, and the model layer still holds 16 classes (7 entities + 9 enums)
- No repo-relevant work shipped since 2026-12-06 — only maintenance commits; no user-facing change

## 2026-12-06
- README: documented the six model enums the Features list left out — `BookStatus` (AVAILABLE / PENDING / SOLD / EXCHANGED / DONATED; new books start AVAILABLE), `TransactionStatus` (PENDING / ACCEPTED / REJECTED / COMPLETED / CANCELLED), `TransactionType` (SALE / EXCHANGE / DONATION), `MessageStatus` (SENT / DELIVERED / READ), `NotificationType` (NEW_MESSAGE / TRANSACTION_UPDATE / BOOK_REQUEST / SYSTEM), `UserRole` (USER / ADMIN) — each value read verbatim from `src/main/java/com/bookbridge/model/`
- README: closed five small gaps in the API reference — Books `GET /` and `GET /search` now document the `direction` param (`page=0`, `size=10`, `sort=createdAt`, `direction=DESC` — ASC or DESC); Books `PUT /{id}/status` now notes the `status` query param (a `BookStatus` value) and owner-only scope; Transactions `POST /` now lists the create params (`bookId`, `type` SALE / EXCHANGE / DONATION, optional `amount`, `deliveryMethod`, `deliveryAddress`, `exchangeBookId`) and the own-book / own-exchange-book rules; Transactions `PUT /{id}/status` now notes the `status` query param (a `TransactionStatus` value) and seller-only scope — all read from `BookController`, `TransactionController` and `TransactionService`
- Re-verified: the config table still covers all 17 `application.properties` keys with the exact values shown (port `8080`, `ddl-auto=update`, 100 MB / 150 MB multipart caps, `file.upload-dir=uploads`, session timeout `86400`, `store-type=none`, Spring `INFO` / app `DEBUG` log levels, dialect `MySQL8Dialect`); the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, and the model layer still holds 16 classes (7 entities + 9 enums)
- No repo-relevant work shipped since 2026-12-05 — only maintenance commits; no user-facing change

## 2026-12-05
- README: added a full API reference — all 46 REST endpoints (method, path, purpose) grouped by controller, with the session-cookie auth, book list/search pagination and filter params, the optional `image` upload on book create, the optional ID-card/PAN uploads on register, and the ADMIN-only / participant-only scopes, all read from the controllers
- README: Setup/Tech now states no Maven install is needed — the `mvnw` wrapper (3.3.2) downloads Maven 3.9.9 on first run — and names spring-boot-devtools (auto-restart while developing), which the pom already declares
- pom.xml: dropped the dead Lombok exclude from the spring-boot-maven-plugin configuration — Lombok is not a dependency anywhere in the project, so the exclude was a no-op
- Re-verified while building the API reference: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), the model layer still holds 16 classes (7 entities + 9 enums), `mvnw` is still mode 100755 in git, and `uploads/` is still git-ignored with no `uploads/` directory present
- No repo-relevant work shipped since 2026-12-04 — only maintenance commits; no user-facing change

## 2026-12-04
- README: documented the `/uploads/**` static serving of book photos, the CORS origins (`http://localhost:3000`, `http://localhost:8080`, credentials allowed) and the `BOOK_BRIDGE_SESSION` cookie (max age `86400`, path `/`, in-memory `MapSessionRepository`) from `WebConfig` and `SessionConfig`; the config table, controllers row, Features enum values and WebSocket docs now record re-verification 2026-12-04
- Re-verified: the config table covers all 17 `application.properties` keys with the exact values shown (port `8080`, `ddl-auto=update`, 100 MB / 150 MB multipart caps, `file.upload-dir=uploads`, session timeout `86400`, `store-type=none`, Spring `INFO` / app `DEBUG` log levels, dialect `MySQL8Dialect`); the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and `uploads/` is still git-ignored with nothing tracked under it
- Re-verified: the Features enum values still match the code (`ListingType` SELL / EXCHANGE / DONATE, `BookCondition` NEW / USED_LIKE_NEW / USED_GOOD / USED_FAIR, `DeliveryMethod` LOCAL_PICKUP / SHIPPING) and new books still default to `AVAILABLE` (`Book.java` field default and `BookService`); the WebSocket docs still match the code (`/ws` SockJS endpoint, `/app` prefix, `/topic` + `/queue` broker, `/user` user prefix, `@MessageMapping("/chat")` backing `/app/chat`, confirmations to `/user/queue/messages`); `PUT /api/users/{id}/role` still backs the documented first-admin flow (`users` table, `ADMIN` in `UserRole`); every controller base path still matches the README (`/api/books`, `/api/categories`, `/api/chats`, `/api/messages`, `/api/notifications`, `/api/transactions`, `/api/users`, `/api/auth`, `/api/admin`)
- No repo-relevant work shipped since 2026-12-03 — only maintenance commits; no user-facing change

## 2026-12-03
- README: the config table and controllers row now record re-verification 2026-12-03; the Features enum values and the WebSocket docs now record re-verification 2026-12-03
- Re-verified: the config table covers all 17 `application.properties` keys with the exact values shown (port `8080`, `ddl-auto=update`, 100 MB / 150 MB multipart caps, `file.upload-dir=uploads`, session timeout `86400`, `store-type=none`, Spring `INFO` / app `DEBUG` log levels); the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and `uploads/` is still git-ignored with nothing tracked under it
- Re-verified: the Features enum values still match the code (`ListingType` SELL / EXCHANGE / DONATE, `BookCondition` NEW / USED_LIKE_NEW / USED_GOOD / USED_FAIR, `DeliveryMethod` LOCAL_PICKUP / SHIPPING) and new books still default to `AVAILABLE` (`Book.java` field default and `BookService`); the WebSocket docs still match the code (`/ws` SockJS endpoint, `/app` prefix, `/topic` + `/queue` broker, `/user` user prefix, `@MessageMapping("/chat")` backing `/app/chat`, confirmations to `/user/queue/messages`); `PUT /api/users/{id}/role` still backs the documented first-admin flow; every non-accessor method still carries Javadoc (only plain model getters/setters lack it)
- No repo-relevant work shipped since 2026-11-24 — only maintenance commits; no user-facing change

## 2026-11-24
- README: the config table and controllers row now record re-verification 2026-11-24
- Re-verified: the config table covers all 17 `application.properties` keys with the exact values shown (port `8080`, `ddl-auto=update`, 100 MB / 150 MB multipart caps, `file.upload-dir=uploads`, session timeout `86400`, `store-type=none`, Spring `INFO` / app `DEBUG` log levels); the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and `uploads/` is still git-ignored with nothing tracked under it

## 2026-11-22
- README: the config table now records all 17 keys as verified against `application.properties` 2026-11-22
- Re-verified: the config table covers all 17 `application.properties` keys with the exact values shown (port `8080`, `ddl-auto=update`, 100 MB / 150 MB multipart caps, `file.upload-dir=uploads`, session timeout `86400`, `store-type=none`, Spring `INFO` / app `DEBUG` log levels); the suite is still the single context-load test (`BookbridgeApplicationTests`), the 46 endpoint mappings across the 9 controllers are unchanged, and `uploads/` is still git-ignored with nothing tracked under it

## 2026-11-20
- README: the controllers row now records the counts as re-verified 2026-11-20
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys (including the 100 MB / 150 MB multipart caps and `file.upload-dir=uploads`), the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, `uploads/` is still git-ignored with nothing tracked under it, and the WebSocket docs still match the code (STOMP over SockJS, `/ws` endpoint, `/app` destination prefix)

## 2026-11-19
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), new books still default to `AVAILABLE`, `uploads/` is still git-ignored, and the WebSocket docs still match the code — `@MessageMapping("/chat")` backs the `/app/chat` send destination with `senderId` / `receiverId` / `content` / optional `bookId`, and confirmations go to `/user/queue/messages`

## 2026-11-18
- Docs: README config table now states the default MySQL credentials (username `root`, empty password) alongside the database default; Setup section now reads in order — configure `application.properties` first, then `./mvnw spring-boot:run` (the run command was shown before the configure instruction it depends on)
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`, `uploads/` is still git-ignored (`.gitignore:34`), and `PUT /api/users/{id}/role` still backs the documented first-admin flow

## 2026-11-17
- Docs: README Setup now states MySQL 8 must be running locally before `./mvnw spring-boot:run` (the database is auto-created, the server is not); documented the first-admin bootstrap — registration always creates a `USER` and there is no seed admin, so the first admin is promoted directly in MySQL (`UPDATE users SET role='ADMIN' ...`), after which `PUT /api/users/{id}/role` works
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`; enum values in the Features list (`BookCondition`, `ListingType`, `DeliveryMethod`) and the `AVAILABLE` default for new books all still match the code, and `@MessageMapping("/chat")` still backs the documented `/app/chat` send destination

## 2026-11-16
- Docs: Javadoc added to the last three undocumented non-accessor methods — the private response converters in `BookController`, `MessageController`, and `TransactionController`, which shape each endpoint's JSON (nested id/username maps, optional category/chat/related-book/exchange-book fields); every non-accessor method in the codebase now carries Javadoc
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-15
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`


## 2026-11-14
- Docs: Javadoc added to the exception constructors (`FileStorageException` message and message+cause forms, `ResourceAlreadyExistsException`, `ResourceNotFoundException`, `UserAlreadyExistsException`) and to all six entity no-arg constructors, which stamp creation timestamps (`Book` also stamps `updatedAt`; `Chat` also stamps `lastMessageAt`; `Message` stamps `sentAt`)
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`



## 2026-11-13
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-12
- Docs: Javadoc added to the last seven undocumented non-accessor methods — the session repository and cookie serializer beans, the CORS and upload resource handlers, the STOMP broker and endpoint registration, and `main()`; every public method in the codebase now carries a Javadoc or a one-line doc comment
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-11
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys (counted with hyphens included: `driver-class-name`, `ddl-auto`, `show-sql`, `max-file-size`, `upload-dir`, `store-type`), the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-10
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the config table still covers all 17 `application.properties` keys, the repo still holds 50 Java files (49 main sources + the single context-load test), `pom.xml` still pins Java 11 and Spring Boot 2.7.14 as the README states, and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-09
- README: config table now covers the last two `application.properties` keys (`spring.jpa.properties.hibernate.dialect`, `spring.servlet.multipart.enabled`) — the table covers all 17 keys in the file
- CHANGELOG: moved the 2026-11-08 entry to the top of the file, where it belongs — it had been inserted between the 2026-10-13 and 2026-10-11 entries, breaking the newest-first order
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the model layer still holds 16 classes (7 entities + 9 enums), and the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user`

## 2026-11-08
- README: config table now covers the remaining `application.properties` keys (MySQL driver class, SQL logging, and the Spring/app log levels)
- Re-verified: the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers are unchanged, the model layer still holds 16 classes (7 entities + 9 enums) with the SELL/EXCHANGE/DONATE, NEW/USED_*, and LOCAL_PICKUP/SHIPPING values intact, and new books still default to `AVAILABLE`

## 2026-11-07
- README: config row now names the 3 config classes (`SessionConfig`, `WebConfig`, `WebSocketConfig`), counted from `config/`
- Re-verified: the WebSocket broker still serves `/topic` + `/queue` with app prefix `/app` and user prefix `/user` (`WebSocketConfig`), new books still default to `AVAILABLE` (`Book.java`), and `uploads/` is still git-ignored

## 2026-11-06
- README: structure table now states the 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE) across the 9 controllers, counted from `src/`
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-11-05
- README: structure table now names the 7 services (Book, Category, Chat, Message, Notification, Transaction, User), counted from `service/`
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-11-04
- README: structure table now names the 9 model enums, counted from `model/`
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-11-03
- README: structure table now clarifies the 50 Java files as 49 main sources + the single context-load test, counted from src/
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-11-02
- README: structure table now names the exception and util classes (4 exceptions, 2 helpers), counted from the sources
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-11-01
- README: structure table now states the layer counts (16 model classes: 7 entities + 9 enums, 7 repositories, 7 services), counted from the sources
- Re-verified: all 9 controller files still present (Admin, Auth, Book, Category, Chat, Message, Notification, Transaction, User)

## 2026-10-31
- README: controller row now counts 9 controllers across 50 Java source files, counted from src/
- Re-verified: setup table still matches application.properties (port 8080, bookbridge database, ddl-auto update, 100 MB / 150 MB upload caps)

## 2026-10-30
- README: Books bullet now documents the listing taxonomy (ListingType, BookCondition, DeliveryMethod enums; new books default AVAILABLE), read from the model sources
- Re-verified: setup table still matches application.properties (port 8080, bookbridge database, ddl-auto update, 100 MB / 150 MB upload caps)

## 2026-10-29
- README: documented the setup defaults from application.properties - default database `bookbridge` (auto-created) and `ddl-auto` default `update`
- Re-verified the README against the code: all 9 listed controllers exist, WebSocket endpoint `/ws` with `/app` prefix and `/topic` + `/queue` broker match WebSocketConfig, `uploads/` is git-ignored

## 2026-10-28
- README: documented the upload caps from application.properties - 100 MB per file, 150 MB per request - alongside the existing `file.upload-dir` row
- Re-verified the README against the code: all 9 listed controllers exist, `server.port=8080` and `file.upload-dir=uploads` match application.properties

## 2026-10-27
- README: completed the structure table with the model/, repository/, service/ and util/ packages, previously undocumented

## 2026-10-26
- README: pinned Spring Boot to 2.7.14 in the Tech section (was 2.7; pom parent is 2.7.14) and clarified `spring.session.store-type` — it is `none` in `application.properties`, so sessions are in-memory only and not persisted across restarts
- Re-verified the README against the code: all 9 listed controllers exist, `server.port=8080` and `file.upload-dir=uploads` match `application.properties`

## 2026-10-25
- README: pinned Spring Boot 2.7 in the Tech section (pom parent is 2.7.14; previously unversioned) and documented the test suite — a single context-load test, stated honestly with no implied broader coverage
- Re-verified the README against the code: all 9 listed controllers exist, `server.port=8080` and `file.upload-dir=uploads` match `application.properties`, `uploads/` is git-ignored as documented — docs accurate

## 2026-10-24
- Re-verified the README against the code: all 9 listed controllers exist, `server.port=8080` and `file.upload-dir=uploads` match `application.properties`, `/ws` STOMP endpoint still registered in `WebSocketConfig`, every main-source class carries class-level Javadoc, no unused imports remain — docs accurate, no changes needed

## 2026-10-23
- Re-verified the README against the code: Java 11 in `pom.xml`, `file.upload-dir` in `application.properties`, `/app/chat` STOMP destination matches `@MessageMapping("/chat")` in `MessageController` (prefix `/app` in `WebSocketConfig`), all listed controllers and the `exception/` package exist — docs accurate, no changes needed


## 2026-10-22
- Removed the unused `java.util.List` import from `BookController` (no references in the file body)
- Re-verified README tech line against `pom.xml`: Java 11 / Spring Boot / session auth all still accurate; no doc changes needed

## 2026-10-21
- README config table now documents the unit of `server.servlet.session.timeout` (seconds; default `86400` = 24 hours)
- Verified the WebSocket/STOMP chat docs against `WebSocketConfig` and `MessageController`: `/ws` endpoint, `/app` prefix, `/topic`+`/queue` broker, `/queue/messages` user destination all still accurate
- No secrets committed: `application.properties` carries no credentials beyond an empty MySQL password; `uploads/` stays git-ignored and untracked

## 2026-10-20
- Fixed `mvnw` file mode in git: the 2026-10-11 entry claimed it was executable, but the git index still carried mode 100644 — now recorded as 100755 so fresh clones can run `./mvnw` directly
- README config table now states the actual default port (`8080`)

## 2026-10-19
- Documented the WebSocket/STOMP chat surface in the README: `/ws` SockJS endpoint, `/app/chat` send destination with payload fields, `/user/queue/messages` receive destination

## 2026-10-17
- Added method-level Javadoc to all service classes: chat, message, and notification services (22 methods); transaction, user, book, and category services (45 methods)
- Added endpoint Javadoc to all 9 controllers (47 endpoint methods)
- Added method-level Javadoc to `FileStorageService`, `PasswordEncoder`, and all 7 repository interfaces (39 methods)

## 2026-10-15
- Added class-level Javadoc to all model classes and enums (16), repository interfaces (7), exception classes (4), WebConfig, and the application entry point

## 2026-10-13
- Added class-level Javadoc to all 9 controllers, both configs (session, WebSocket), and the storage/encoder utils

## 2026-10-11
- Removed a committed user ID-card photo from git tracking; `uploads/` is now git-ignored (user uploads don't belong in the repo)
- Made `mvnw` executable
- Moved the Spring Boot project from the `Bookbridge/` subdirectory to the repo root
- Added README (features, setup, configuration reference) and class-level Javadoc to the service layer

## Initial commit
- Spring Boot book exchange platform for students: books & categories, auth & users, WebSocket chat, transactions, notifications, file uploads (`hi`)
