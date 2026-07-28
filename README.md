# devlog

미니 블로그와 개발 일기를 겸하는 개인용 풀스택 웹 애플리케이션입니다.

- **블로그** — 누구나 읽을 수 있는 공개 포스트 (태그, 검색, 댓글)
- **개발 일기** — 작성자 본인만 볼 수 있는 비공개 TIL/회고

Next.js + Spring Boot 풀스택 구성을 직접 스캐폴딩하고 운영하며 실제 서비스 흐름을 익히는 학습용 프로젝트입니다.

## 기술 스택

| 영역 | 기술 |
|------|------|
| Frontend | Next.js (App Router) + TypeScript + Tailwind CSS |
| Backend | Spring Boot + Spring Data JPA + MySQL |
| Auth | Spring Security + JWT (access/refresh 분리) |
| Test | JUnit 5 + MockMvc (backend), Vitest + Testing Library (frontend) |

## 프로젝트 구조

```
devlog/
├── frontend/   # Next.js + TS + Tailwind
├── backend/    # Spring Boot + JPA + MySQL
├── CLAUDE.md   # 아키텍처/컨벤션/API 문서
└── README.md
```

## 시작하기

### Backend

사전 준비: JDK 17, 로컬 MySQL(데이터베이스 `devlog`).

```bash
cd backend
DB_USERNAME=devlog DB_PASSWORD=<비밀번호> JWT_SECRET=<32자 이상 랜덤 문자열> ./gradlew bootRun
```

서버는 기본적으로 `http://localhost:8080` 에서 실행됩니다. 필요한 환경 변수는 `backend/src/main/resources/application.yml` 참고.

테스트 실행:

```bash
cd backend
./gradlew test
```

### Frontend

```bash
cd frontend
npm install
npm run dev
```

`http://localhost:3000` 에서 확인할 수 있습니다.

테스트 실행:

```bash
cd frontend
npm test
```

## API 문서

인증 방식, 엔드포인트 전체 목록(요청/응답 스키마, 에러 코드 포함)은 [CLAUDE.md의 "10. 백엔드 API 문서"](CLAUDE.md#10-백엔드-api-문서) 섹션에 정리되어 있습니다.

## 기여 가이드

브랜치 전략, 커밋 컨벤션, 코딩 규칙, TDD 규칙은 [CLAUDE.md](CLAUDE.md)를 참고하세요.
