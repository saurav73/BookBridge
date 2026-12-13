# BookBridge

**Book exchange platform for students** — a Spring Boot backend for buying, selling, and exchanging second-hand books, with real-time chat between buyers and sellers.

## Features

- **Books & categories** — list books, browse by category (`BookController`, `CategoryController`); listings are SELL, EXCHANGE or DONATE, conditions NEW / USED_LIKE_NEW / USED_GOOD / USED_FAIR, delivery LOCAL_PICKUP or SHIPPING, and new books start AVAILABLE
- **Auth & users** — registration/login, user profiles, admin panel (`AuthController`, `UserController`, `AdminController`)
- **Real-time chat** — WebSocket-based messaging between users (`ChatController`, `MessageController`, `WebSocketConfig`)
- **Transactions** — buy/sell/exchange flows (`TransactionController`)
- **Notifications** — in-app notifications (`NotificationController`)
- **File uploads** — book photos stored under `uploads/` (git-ignored; configure via `file.upload-dir`) and served back at `/uploads/**` by `WebConfig`

The listing enum values above (SELL / EXCHANGE / DONATE, NEW / USED_LIKE_NEW / USED_GOOD / USED_FAIR, LOCAL_PICKUP / SHIPPING) and the AVAILABLE default for new books were re-verified against `model/` and `BookService` 2026-12-04.

The remaining six enums in `model/` were verified against the source 2026-12-06: `BookStatus` (AVAILABLE / PENDING / SOLD / EXCHANGED / DONATED; new books start AVAILABLE), `TransactionStatus` (PENDING / ACCEPTED / REJECTED / COMPLETED / CANCELLED), `TransactionType` (SALE / EXCHANGE / DONATION), `MessageStatus` (SENT / DELIVERED / READ), `NotificationType` (NEW_MESSAGE / TRANSACTION_UPDATE / BOOK_REQUEST / SYSTEM), `UserRole` (USER / ADMIN).

## Tech

Java 11, Spring Boot 2.7.14, Spring Session (session-based auth, see `SessionConfig`; there is no Spring Security dependency in `pom.xml`), WebSocket, JPA/Hibernate, MySQL, Maven (via the `mvnw` wrapper — no Maven install needed; the wrapper downloads Maven 3.9.9 on first run), spring-boot-devtools (auto-restart while developing).

## Setup

MySQL 8 must be running locally first — the `bookbridge` database is
auto-created on connect (`createDatabaseIfNotExist=true`), but the server
itself has to be up.

Configure in `src/main/resources/application.properties` first (see the
table below), then run:

```bash
./mvnw spring-boot:run
```

| Key | Purpose |
|---|---|
| `server.port` | HTTP port (default `8080`) |
| `spring.datasource.url` / `username` / `password` | MySQL connection (default database `bookbridge`, auto-created via `createDatabaseIfNotExist=true`; defaults: username `root`, empty password) |
| `spring.jpa.hibernate.ddl-auto` | Schema handling (default `update`) |
| `file.upload-dir` | Where uploaded photos are stored (`uploads/`, not committed) |
| `spring.servlet.multipart.enabled` | Multipart upload handling (`true`) |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | Upload caps: 100 MB per file, 150 MB per request |
| `spring.datasource.driver-class-name` | JDBC driver (`com.mysql.cj.jdbc.Driver`) |
| `spring.jpa.show-sql` / `spring.jpa.properties.hibernate.format_sql` | Log SQL statements (`true`) and format them (`true`) |
| `spring.jpa.properties.hibernate.dialect` | SQL dialect (`org.hibernate.dialect.MySQL8Dialect`) |
| `logging.level.org.springframework` / `logging.level.com.bookbridge` | Log levels: Spring `INFO`, app code `DEBUG` |
| `server.servlet.session.timeout` | Session timeout in seconds (default `86400` = 24 hours) |
| `spring.session.store-type` | Session storage backend — set to `none` in `application.properties`, so sessions are in-memory only and are not persisted across restarts |

All 17 keys above verified against `src/main/resources/application.properties` 2026-12-04 — every key is present with the value shown.

Sessions use a `BOOK_BRIDGE_SESSION` cookie (max age `86400`, path `/`), backed by the in-memory `MapSessionRepository` in `SessionConfig`. `WebConfig` also allows CORS from `http://localhost:3000` and `http://localhost:8080` (methods GET, POST, PUT, DELETE and OPTIONS, all headers, credentials allowed, preflight cached 3600 seconds).

**First admin:** registration always creates a `USER` and there is no seed
admin, so promote the first admin directly in MySQL
(`UPDATE users SET role='ADMIN' WHERE username='<name>';`). After that, an
admin can change roles via `PUT /api/users/{id}/role?role=ADMIN`.

**Upload storage:** `FileStorageService` stores each upload under a
subdirectory of `file.upload-dir` — `book_images/` for book photos,
`id_cards/` and `pan_documents/` for the registration documents —
under a generated UUID filename that keeps the original extension; no
file-type validation is applied beyond the multipart size caps above.
Replacing a book photo or a user document deletes the old file, and
deleting a book or user deletes its stored files. Note the whole
upload tree is served at `/uploads/**` by `WebConfig`, documents
included, so anyone who knows a stored path can fetch it.

## Real-time chat over WebSocket

Live chat uses STOMP over SockJS. Connect to `/ws`, then:

- **Send** a message to `/app/chat` with a payload containing
  `senderId`, `receiverId`, `content`, and optional `bookId`
- **Receive** messages on the user destination `/user/queue/messages`
  (the simple broker also serves `/topic` and `/queue`)

Message history and REST endpoints for chat live under
`MessageController` (`/api/messages`).

Verified against `WebSocketConfig` and `MessageController` 2026-12-04:
`/ws` SockJS endpoint, `/app` application prefix, `/topic` + `/queue`
broker, `/user` user prefix, and `@MessageMapping("/chat")` backing the
`/app/chat` send destination, with confirmations to
`/user/queue/messages`.

## API reference

All 46 REST endpoints, counted from `src/main/java/` 2026-12-05.
Base URL is `http://localhost:8080` (see `server.port`). Auth is
session-based: log in once and the `BOOK_BRIDGE_SESSION` cookie
authenticates later calls.

Ten endpoints do not check the session at all and work logged out:
`POST /api/auth/register`, `POST /api/auth/login`,
`POST /api/auth/logout`, `GET /api/books/`, `GET /api/books/{id}`,
`GET /api/books/user/{userId}`, `GET /api/books/search`,
`GET /api/categories/`, `GET /api/categories/{id}` and
`GET /api/users/{id}`. Every other endpoint requires a logged-in
session (or the ADMIN role, where noted below).

List ordering is fixed in the repositories, not client-selectable
(outside the paginated book lists): chats come back most recently
active first (`lastMessageAt` descending), a chat's messages oldest
first (`sentAt` ascending), and notifications — both the full and
unread lists — newest first (`createdAt` descending).

### Auth — `/api/auth`

| Method | Path | What it does |
|---|---|---|
| POST | `/register` | Register a new user (`username`, `email`, `password`, `fullName` all required; optional ID-card and PAN document uploads `idCardImage`, `panDocumentImage`) |
| POST | `/login` | Log in, start a session (`username`, `password`) |
| POST | `/logout` | Log out, end the session |
| GET | `/current-user` | The currently logged-in user |

Register returns `id`, `username`, `email`, `fullName` and a `message`
(no `role`); login returns the same fields plus `role`; current-user
returns them without the `message`; logout returns only a `message`.

### Admin — `/api/admin`

| Method | Path | What it does |
|---|---|---|
| GET | `/dashboard` | Admin dashboard statistics; ADMIN role only — returns counts: `totalUsers`, `totalBooks`, `availableBooks`, `soldBooks`, `exchangedBooks`, `donatedBooks`, `booksForSale`, `booksForExchange`, `booksForDonation`, `totalTransactions`, `pendingTransactions`, `completedTransactions`, `saleTransactions`, `exchangeTransactions`, `donationTransactions` |

### Books — `/api/books`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | List books, paginated (`page=0`, `size=10`, `sort=createdAt`, `direction=DESC` — ASC or DESC) |
| GET | `/{id}` | One book by id |
| GET | `/user/{userId}` | Books listed by one user, paginated (`page=0`, `size=10`) |
| GET | `/my-books` | The logged-in user's own books, paginated (`page=0`, `size=10`) |
| GET | `/search` | Search by keyword, category, condition, listing type and price range (`keyword`, `categoryId`, `condition`, `listingType`, `minPrice`, `maxPrice`, `page=0`, `size=10`, `sort=createdAt`, `direction=DESC` — ASC or DESC, paginated) |
| POST | `/` | Create a listing (multipart form; required `title`, `author`, `categoryId`, `condition`, `listingType`; optional `price`, `description`, `image` photo) |
| PUT | `/{id}` | Update a listing — all fields optional (partial update: `title`, `author`, `categoryId`, `condition`, `listingType`, `price`, `description`, `image`); the book owner only |
| PUT | `/{id}/status` | Change a book's status (`status` query param, a `BookStatus` value); the book owner only |
| DELETE | `/{id}` | Delete a listing; the book owner only |

The four paginated book lists (`GET /api/books/`, `/user/{userId}`,
`/my-books` and `/search`) return an envelope, not a bare array:
`books` (the page of listings) plus `currentPage`, `totalItems` and
`totalPages`.

Search semantics (`BookRepository.advancedSearch`): `keyword` defaults
to empty and matches as a case-insensitive substring of `title` or
`author`; only `AVAILABLE` books are returned, whatever filters are
given. `minPrice` / `maxPrice` are inclusive bounds, and a
`categoryId` that does not exist is silently ignored (the category
filter is dropped rather than returning an error or an empty page).

Each book object carries `id`, `title`, `author`, `condition`,
`listingType`, `price`, `description`, `imagePath`, `status`,
`createdAt` and `updatedAt`, plus a nested `owner` (`id`, `username`)
and, only when the book has one, a nested `category` (`id`, `name`).

### Categories — `/api/categories`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | All categories |
| GET | `/{id}` | One category by id |
| POST | `/` | Create a category (`name` required, `description` optional); ADMIN role only |
| PUT | `/{id}` | Update a category — both fields optional (partial update: `name`, `description`); ADMIN role only |
| DELETE | `/{id}` | Delete a category; ADMIN role only |

Category objects carry only `id`, `name` and `description`; create and
update responses add a `message` field.

### Chats — `/api/chats`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | The logged-in user's chats |
| GET | `/{id}` | One chat by id; participants only |
| POST | `/find-or-create` | Find the chat with another user (`userId` required, optional `bookId`) or create it |
| DELETE | `/{id}` | Delete a chat; participants only |

Chat objects carry `id`, a nested `otherUser` (`id`, `username` — the other
participant, relative to the logged-in user), `createdAt` and
`lastMessageAt`, plus a nested `relatedBook` (`id`, `title`) only when the
chat is about a book. `POST /find-or-create` returns the same shape; delete
returns only a `message`.

### Messages — `/api/messages`

| Method | Path | What it does |
|---|---|---|
| GET | `/chat/{chatId}` | Messages in one chat; participants only |
| POST | `/send` | Send a message (`receiverId`, `content` required, optional `bookId`; REST path; live chat also works over WebSocket, see above) |
| PUT | `/{id}/read` | Mark a message read |
| DELETE | `/{id}` | Delete a message |
| GET | `/unread-count` | Unread message count for the logged-in user |

Each message carries `id`, nested `sender` and `receiver` (`id`,
`username`), `content`, `sentAt`, `readAt` and `status`, plus `chatId`
when the message belongs to a chat and a nested `relatedBook` (`id`,
`title`) only when one is set. `GET /unread-count` returns
`{"unreadCount": <n>}`; delete returns only a `message`. Reading a chat's
messages (`GET /chat/{chatId}`) marks them all read for the logged-in
user as a side effect; mark-read is receiver-only and delete is
sender-only.

Message status lifecycle (`MessageService`): a sent message starts
`SENT`, and marking it read (singly or via the chat-read sweep) sets
`READ` and stamps `readAt`. The third `MessageStatus` value,
`DELIVERED`, is defined in the enum but no code path ever sets it, so
clients only ever observe `SENT` or `READ` today.

### Notifications — `/api/notifications`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | The logged-in user's notifications |
| GET | `/unread` | Unread notifications |
| GET | `/unread-count` | Unread notification count |
| PUT | `/{id}/read` | Mark a notification read |
| PUT | `/mark-all-read` | Mark all notifications read |
| DELETE | `/{id}` | Delete a notification |

Notification objects carry `id`, `message`, `type`, `link`, `read`,
`createdAt` and `readAt`; the `/unread` list drops `read` and `readAt`.
`GET /unread-count` returns `{"unreadCount": <n>}`; mark-all-read returns
a `message` ("All notifications marked as read") and delete returns a
`message` ("Notification deleted successfully"). Mark-read and delete are
recipient-only.

What creates notifications: sending a message creates a `NEW_MESSAGE`
notification for the receiver (link `/chats/{chatId}`); creating a
transaction creates a `TRANSACTION_UPDATE` for the seller and every
status change creates one for the buyer (link
`/transactions/{transactionId}`). The other two `NotificationType`
values are not produced by any flow today: `BOOK_REQUEST` is never
created anywhere, and `SYSTEM` is only set by
`NotificationService.createSystemNotification`, which has no caller.

### Transactions — `/api/transactions`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | All transactions; ADMIN role only |
| GET | `/{id}` | One transaction; participants and admins only |
| GET | `/my-sales` | The logged-in user's sales |
| GET | `/my-purchases` | The logged-in user's purchases |
| POST | `/` | Create a transaction (`bookId`, `type` SALE / EXCHANGE / DONATION, optional `amount`, `deliveryMethod`, `deliveryAddress`, `exchangeBookId`); you cannot transact on your own book, and an exchange book offered must be your own |
| PUT | `/{id}/status` | Change a transaction's status (`status` query param, a `TransactionStatus` value); the seller only |
| DELETE | `/{id}` | Delete a transaction; the seller or buyer only |

Every transaction response carries `id`, a nested `book` (`id`, `title`,
`author`, `imagePath`), nested `seller` and `buyer` (`id`, `username`),
`type`, `status`, `amount`, `createdAt`, `completedAt`, `deliveryMethod`
and `deliveryAddress`, plus a nested `exchangeBook` (same book shape)
only when one is named. Delete returns only a `message`.

Transaction lifecycle (`TransactionService`): a new transaction starts
`PENDING` and immediately moves its book to `PENDING` too. From `PENDING`
the seller may move it to `ACCEPTED`, `REJECTED` or `CANCELLED`; from
`ACCEPTED` only to `COMPLETED` or `CANCELLED`; `REJECTED`, `CANCELLED`
and `COMPLETED` are terminal — any other transition is rejected as
invalid. The book follows: `ACCEPTED` keeps it `PENDING`,
`REJECTED`/`CANCELLED` return it to `AVAILABLE`, and `COMPLETED` sets it
`SOLD`, `EXCHANGED` or `DONATED` by transaction type and stamps
`completedAt`.

### Users — `/api/users`

| Method | Path | What it does |
|---|---|---|
| GET | `/` | All users; ADMIN role only |
| GET | `/{id}` | One user by id |
| PUT | `/{id}` | Update a user — all fields optional (`username`, `email`, `fullName`, `password`, `idCardImage`, `panDocumentImage`); the user themselves or ADMIN |
| PUT | `/{id}/role` | Change a user's role (`role` query param required, a `UserRole` value USER / ADMIN; ADMIN only; also the first-admin bootstrap, see above) |
| DELETE | `/{id}` | Delete a user; the user themselves or ADMIN (deleting your own account ends the session) |

User objects differ by endpoint: the admin list carries `id`,
`username`, `email`, `fullName`, `role`, `createdAt` and `lastLogin`;
`GET /{id}` drops `lastLogin`; update returns `id`, `username`,
`email`, `fullName` and a `message`; role change returns `id`,
`username`, `role` and a `message`.

Access rules above verified against the controllers and services 2026-12-07: category writes and `GET /api/users` are ADMIN-only (`userService.isAdmin`, 403 otherwise); book update/delete are owner-only (`BookService`); transaction delete is seller-or-buyer only (`TransactionService`, and deleting a PENDING transaction returns its book to AVAILABLE); single-chat and chat-message reads are participant-only.

## Errors

On success, five creates return 201 (`POST /api/auth/register`,
`POST /api/books/`, `POST /api/categories/`, `POST /api/messages/send`
and `POST /api/transactions/`); every other successful endpoint
returns 200.

Failures return a JSON body with a single `error` field, e.g. `{"error": "Not authenticated"}`. There is no global `@ControllerAdvice`; each controller maps failures itself:

| Status | When |
|---|---|
| 400 | Validation or service errors — most controllers catch `Exception` and return its message with 400 (e.g. transacting on your own book, editing a book you do not own) |
| 401 | Not logged in (`Not authenticated`), or wrong credentials at login (`Invalid username or password`) |
| 403 | Logged in but not allowed — non-admin on an ADMIN-only endpoint, non-owner on an owner-only endpoint, non-participant on a chat (`Unauthorized access`) |
| 404 | Missing resource, via `ResourceNotFoundException` (book, category, user, chat, message, notification, transaction) |
| 409 | Duplicate username or email on register (`UserAlreadyExistsException`); duplicate category name (`ResourceAlreadyExistsException`) |
| 500 | File-storage failures (`FileStorageException` has no `@ResponseStatus`, so a failed upload surfaces as 500), and any other uncaught error |

Verified against the controllers, the services, and `exception/` 2026-12-07.

## Tests

```bash
./mvnw test
```

The suite is currently a single Spring context-load test
(`BookbridgeApplicationTests`); there are no controller or service tests yet.

## Project structure

| Path | What it is |
|---|---|
| `src/main/java/com/bookbridge/controller/` | REST + WebSocket controllers (9 controllers; 49 main Java sources + the single context-load test = 50 Java files in total, counted from `src/`) — the 9 controllers expose 46 endpoint mappings (22 GET, 8 POST, 9 PUT, 7 DELETE), counted from `src/main/java/` and re-verified 2026-12-04 |
| `src/main/java/com/bookbridge/config/` | 3 config classes: `SessionConfig` (session-based auth), `WebConfig`, and `WebSocketConfig` (STOMP over SockJS) — counted from `config/` |
| `src/main/java/com/bookbridge/model/` | JPA entities — 16 classes: 7 entities (`Book`, `Category`, `Chat`, `Message`, `Notification`, `Transaction`, `User`) + 9 enums (`BookCondition`, `BookStatus`, `DeliveryMethod`, `ListingType`, `MessageStatus`, `NotificationType`, `TransactionStatus`, `TransactionType`, `UserRole`), counted from `model/` |
| `src/main/java/com/bookbridge/repository/` | Spring Data repositories (7, counted from `repository/`) |
| `src/main/java/com/bookbridge/service/` | Business logic (7 services: Book, Category, Chat, Message, Notification, Transaction, User, counted from `service/`) |
| `src/main/java/com/bookbridge/util/` | File storage + password helpers (`FileStorageService`, `PasswordEncoder`) |
| `src/main/java/com/bookbridge/exception/` | 4 domain exceptions (`FileStorageException`, `ResourceAlreadyExistsException`, `ResourceNotFoundException`, `UserAlreadyExistsException`) |
| `src/main/resources/application.properties` | All configuration |
| `CHANGELOG.md` | Dated build history |
