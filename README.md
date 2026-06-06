# Realtime Chat Platform

A full-stack **real-time chat application** with **1:1 audio/video calls**, built as a portfolio project.

**Repository:** [github.com/sandhya-nts/realtime-chat-platform](https://github.com/sandhya-nts/realtime-chat-platform)

## Highlights

- JWT authentication with Spring Security
- Real-time messaging via **STOMP over SockJS WebSocket**
- **WebRTC** peer-to-peer audio/video with server-side signaling
- Read receipts (delivered / read ticks)
- Call history and speech-to-text call transcripts
- MySQL schema managed with **Flyway** migrations

## Tech stack

| Layer | Technologies |
|-------|----------------|
| Backend | Java 17, Spring Boot 3.2, Spring Data JPA |
| Security | Spring Security, JWT |
| Real-time | STOMP, SockJS, WebSocket |
| Calls | WebRTC (browser P2P media + server signaling) |
| Database | MySQL 8, Flyway |
| Frontend | Static HTML, CSS, JavaScript |

## Features

- User registration and login
- 1:1 direct conversations
- Text messages (REST + live WebSocket broadcast)
- Read receipts and unread indicators
- 1:1 audio and video calls
- Call session history with duration and status
- In-call speech transcription (Web Speech API) stored per call

## Architecture (simplified)

```
Browser A  <--REST/JWT-->  Spring Boot  <--REST/JWT-->  Browser B
     |                           |                           |
     +-------- STOMP /ws (chat, signaling) ------------------+
     |                                                       |
     +---------------- WebRTC (audio/video P2P) ------------+
```

- **Chat & call control** flow through the server over WebSocket.
- **Audio/video media** flows directly between browsers via WebRTC.

## Prerequisites

- JDK 17+
- Maven 3.9+
- Docker (recommended for MySQL)

## Quick start

1. **Start MySQL**

```bash
docker compose up -d
```

Docker exposes MySQL on port **3307** with user `chat` / password `chat`.

2. **Run the application**

```bash
mvn spring-boot:run
```

3. **Open the UI**

- http://localhost:8085

4. **Try it**

Open two browser windows (normal + incognito), register two users, start a conversation, send messages, then try **Audio call** or **Video call**.

## Configuration

Defaults in `application.yml` match **Docker** (`127.0.0.1:3307`, user `chat` / password `chat`).

For **local MySQL** (without Docker), copy the example file and edit your credentials:

```bash
cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
```

That file is gitignored and loaded automatically — no extra profile flag needed.

Override with environment variables if you prefer:

| Variable | Default (Docker) | Description |
|----------|------------------|-------------|
| `DB_URL` | `jdbc:mysql://127.0.0.1:3307/chat_platform?...` | MySQL JDBC URL |
| `DB_USERNAME` | `chat` | Database user |
| `DB_PASSWORD` | `chat` | Database password |
| `JWT_SECRET` | (dev placeholder) | JWT signing secret — change for production |

## API overview

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/auth/register` | Register |
| POST | `/api/auth/login` | Login |
| GET | `/api/auth/me` | Current user |
| GET | `/api/users` | List users |
| GET | `/api/conversations` | My conversations |
| POST | `/api/conversations` | Create/get direct chat `{ "otherUserId": 2 }` |
| GET | `/api/conversations/{id}/messages` | Message history |
| POST | `/api/conversations/{id}/messages` | Send message |
| GET | `/api/conversations/{id}/calls` | Call history |
| GET | `/api/conversations/{id}/calls/{callId}` | Call detail + transcript |

### WebSocket

- **Endpoint:** `/ws` (SockJS)
- **Connect headers:** `Authorization: Bearer <token>` or `token: <jwt>`
- **Subscribe:** `/topic/conversation.{id}`, `/user/queue/signals`, `/user/queue/receipts`
- **Send:** `/app/chat.send`, `/app/signal`

### Signaling types

`CALL_INVITE`, `CALL_ACCEPT`, `CALL_REJECT`, `CALL_END`, `RTC_OFFER`, `RTC_ANSWER`, `RTC_ICE`

## Project structure

```
realtime-chat-platform/
├── docker-compose.yml
├── pom.xml
└── src/main/
    ├── java/com/chatplatform/
    │   ├── config/          # Security, WebSocket, JWT
    │   ├── controller/      # REST + STOMP handlers
    │   ├── domain/          # JPA entities
    │   ├── repository/
    │   ├── service/
    │   └── security/
    └── resources/
        ├── db/migration/    # Flyway SQL
        └── static/          # Web UI
```

## Production notes

- WebRTC requires **HTTPS** outside localhost
- Strict networks often need a **TURN** server (not included here)
- Use strong secrets and environment variables for credentials

## Author

**Sandhya** — [github.com/sandhya-nts](https://github.com/sandhya-nts)

## License

Portfolio / learning use.
