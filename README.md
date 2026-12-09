<div align="center">
  <img src=".github/logo.png" alt="Coming" width="180" />

  <br />
  <br />

  **Jpop 아티스트 내한 공연 정보 통합 플랫폼**

  아티스트·공연·발매 데이터를 서빙하는 REST API 서버

  <br />

  [![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](build.gradle)
  [![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.0.6-6DB33F?style=flat-square&logo=springboot&logoColor=white)](build.gradle)
  [![Gradle](https://img.shields.io/badge/Gradle-02303A?style=flat-square&logo=gradle&logoColor=white)](build.gradle)
  [![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
  [![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat-square&logo=redis&logoColor=white)](https://redis.io/)
  [![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)](Dockerfile)
  [![CI](https://img.shields.io/github/actions/workflow/status/Cominggg/Backend/ci.yml?style=flat-square&logo=githubactions&logoColor=white&label=CI)](https://github.com/Cominggg/Backend/actions/workflows/ci.yml)
  [![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)](LICENSE)

  <br />

  **[→ www.comingg.com](https://www.comingg.com)**

</div>

---

## 소개

**Coming**은 Jpop 아티스트의 내한 공연·음악 발매 정보를 한곳에서 보고, 아티스트 팔로우·공연 캘린더·별점·커뮤니티를 쓸 수 있는 서비스입니다. 웹: [www.comingg.com](https://www.comingg.com)

이 레포는 그 REST API 서버(Spring Boot)입니다.

- 웹([Frontend](https://github.com/Cominggg/Frontend))과 앱([App](https://github.com/Cominggg/App))이 호출하는 API 제공
- 인증(OAuth2·JWT), 공연·발매 조회, 커뮤니티, 관리자 기능과 DB 스키마(Flyway) 관리
- 공연·아티스트 데이터 수집은 [Data](https://github.com/Cominggg/Data) 파이프라인이 맡고, 이 서버는 관리자 기능에서 수집 요청을 보냄

## 핵심 도메인

`com.Coming.Backend` 아래 15개 도메인 패키지로 나뉩니다.

| 도메인 | 주요 기능 |
|--------|-----------|
| `auth` | OAuth2 로그인(웹 Google/Kakao, 앱 Google/Kakao/Apple SDK 토큰 검증), JWT 발급·재발급(Access 30분·Refresh 7일), Redis 블랙리스트 로그아웃 |
| `artist` | 아티스트 조회, 팔로우 |
| `concert` | 공연 조회, 예매 링크, 셋리스트, 인기순 정렬, 별점 등록 |
| `calendar` | 사용자 공연 캘린더 등록/조회 |
| `release` | 아티스트별 음악 발매(앨범/싱글/EP) 정보, 별점 등록 |
| `rating` | 공연·발매 별점 저장 및 평균 집계 |
| `post` | 커뮤니티 게시글·댓글, 추천·좋아요, 아티스트/공연/발매 멘션 태그, 통합 검색 |
| `report` | 게시글·댓글 신고, 이벤트 기반 알림 |
| `notice` | 공지사항 조회 |
| `policy` | 약관·개인정보처리방침 버전 관리, 개정 시 Spring Batch 기반 안내 메일 발송 |
| `user` | 마이페이지 (다가오는 공연, 관람 이력, 내 문의) |
| `inquiry` | 문의 등록·조회, 이벤트 기반 알림 |
| `upload` | 이미지 업로드(R2 presigned URL), 미연결 업로드 정리 |
| `app` | 앱 최소 지원 버전 조회 |
| `admin` | 관리자 전용 기능 (아티스트·공연·공지·문의·신고 관리, 데이터 파이프라인 수집 요청) |

에러 응답은 `{ "code", "message" }`, 목록 응답은 `{ content, page, size, totalElements, totalPages }` 형식으로 통일합니다.

## 기술 스택

| 분류 | 내용 |
|------|------|
| Language | Java 21 |
| Framework | Spring Boot 4.0.6 |
| DB | PostgreSQL + Flyway |
| Cache / Rate Limit | Redis, Bucket4j |
| Auth | OAuth2 (Google / Kakao) + JWT |
| ORM | Spring Data JPA |
| API 문서 | springdoc-openapi |
| 모니터링 | Actuator + Micrometer(Prometheus) + Grafana |
| 배치 · 메일 | Spring Batch, Spring Mail + Thymeleaf |
| 부하 테스트 | k6 |
| CI/CD | GitHub Actions → GHCR → SSH 배포 |
| 컨테이너 | Docker |

## 구조

```
.
├── src/main/java/com/Coming/Backend/
│   ├── auth/ artist/ concert/ calendar/ release/ rating/ post/   # 도메인 패키지
│   ├── report/ notice/ policy/ user/ inquiry/ upload/ app/ admin/  # (대체로 controller·service·repository·entity·dto)
│   └── common/              # config · entity · exception · response · filter · aspect · discord · util
├── src/main/resources/
│   ├── db/migration/        # Flyway 마이그레이션 (V1~V50)
│   ├── templates/           # 메일 Thymeleaf 템플릿
│   └── application*.yaml
├── src/test/java/           # 구현과 같은 패키지 구조
├── load-test/               # k6 시나리오·시딩 스크립트
├── monitoring/              # Prometheus · Grafana 설정
├── scripts/deploy.sh        # 블루-그린 배포
├── .github/workflows/       # ci.yml · cd.yml
├── .claude/                 # 에이전트·훅·권한 설정
└── Dockerfile
```

### ERD

Spring Batch 메타 테이블은 제외했습니다. FK는 대부분 DB 제약 없이 애플리케이션 레벨에서 관리하는 논리적 참조이며, 별점·신고·문의·멘션 태그는 `target_type + target_id` 다형 참조를 사용합니다.

<p align="center">
  <a href=".github/erd.png"><img src=".github/erd.png" alt="ERD" width="100%" /></a>
</p>

### 배포 아키텍처

<p align="center">
  <img src=".github/deploy-architecture.png" alt="배포 아키텍처" width="800" />
</p>

## 시작하기

### 요구 사항

- Java 21 (Gradle은 `./gradlew` 포함)
- PostgreSQL, Redis

### 환경 변수

루트 `.env`를 `build.gradle`이 `bootRun`·`test`에 주입합니다(gitignore 대상, 값은 레포에 없음). 기본값이 없어 반드시 필요한 이름은 다음과 같습니다.

`JWT_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`, `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_REDIRECT_URI`, `WITHDRAWN_ID_HMAC_KEY`, `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET`, `IMAGE_PUBLIC_BASE_URL`

<details>
<summary>기본값이 있는 변수와 <code>prod</code> 전용 변수, R2 로컬 더미 값</summary>

- 기본값이 있어 필요할 때만: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `CORS_ALLOWED_ORIGINS`, `OAUTH2_REDIRECT_BASE_URI`, `WEB_BASE_URL`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `KAKAO_APP_ID`, `KAKAO_ADMIN_KEY`, `APPLE_BUNDLE_ID`, `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY`, `DATA_PIPELINE_BASE_URL`, `DATA_PIPELINE_SECRET`, `SETLISTFM_API_KEY`, `APP_MIN_VERSION_CODE_ANDROID`, `APP_MIN_VERSION_CODE_IOS`, `IMAGE_USER_UPLOAD_OPEN_AT`
- `prod` 프로파일에서만 필요: `DISCORD_WEBHOOK_4XX_URL`, `DISCORD_WEBHOOK_5XX_URL`, `DISCORD_WEBHOOK_INQUIRY_URL`, `DISCORD_WEBHOOK_REPORT_URL` (`MAIL_USERNAME`·`MAIL_PASSWORD`도 `prod`에서는 필수)
- R2 변수 5개는 값이 없으면 기동·테스트가 실패합니다. 업로드를 쓰지 않는 로컬 실행과 테스트(R2는 mock)는 더미 값이면 됩니다.

  ```
  R2_ACCOUNT_ID=local
  R2_ACCESS_KEY_ID=local
  R2_SECRET_ACCESS_KEY=local
  R2_BUCKET=local-bucket
  IMAGE_PUBLIC_BASE_URL=https://img.local.test
  ```

</details>

### 실행

PostgreSQL·Redis를 먼저 띄웁니다. Redis가 꺼져 있으면 연결 실패가 Bean 생성 예외로 나타나 원인이 바로 드러나지 않으니 주의하세요.

```bash
brew services start postgresql@18
docker start redis

./gradlew bootRun
```

<details>
<summary>그 밖의 명령</summary>

```bash
./gradlew build                                                              # 빌드
./gradlew test --tests "com.Coming.Backend.artist.service.ArtistServiceTest"   # 단일 클래스 테스트
./load-test/run.sh concert/list smoke                                        # 부하 테스트 (모니터링 · 부하 테스트 절 참고)
```

</details>

## 테스트

CI와 같은 조건(PostgreSQL·Redis 필요)으로 실행합니다. 리포지토리 테스트는 H2가 아니라 실제 PostgreSQL을 씁니다.

```bash
./gradlew test
```

## CI/CD · 배포

- **CI** (`ci.yml`): `main`/`develop` 대상 PR을 열 때와 PR 브랜치에 push할 때 실행됩니다. PostgreSQL·Redis 컨테이너로 전체 테스트를 돌리고 Docker 이미지 빌드를 검증합니다. 병합 뒤 push에서는 다시 돌리지 않습니다.
- **CD** (`cd.yml`): `main` push(= `develop` → `main` 병합) 시 이미지를 GHCR에 올리고, Lightsail 인스턴스에 SSH로 접속해 `scripts/deploy.sh`를 실행합니다.
- **무중단 배포**: standby 슬롯(`be-blue` :8080 / `be-green` :8081)에 새 이미지를 pull → `/actuator/health` 통과 → Nginx upstream 전환 → 이전 슬롯 정지 순입니다. 실패하면 새 슬롯을 내리고 중단합니다.
- 작업 브랜치 → `develop` → (여러 작업 누적 후) `main` 순으로 병합합니다.

### 모니터링 · 부하 테스트

- `docker-compose.monitoring.yml`: 로컬 Prometheus + Grafana. 기본 설정은 Actuator `health`만 노출하고 Swagger UI·api-docs도 꺼져 있어, 수집(`/actuator/prometheus`)과 API 문서는 로컬 설정에서 켜야 합니다.
- `load-test/run.sh <도메인/시나리오> [smoke|load|stress]`: 더미 데이터 시딩 → k6 실행 → 정리를 한 번에 수행합니다. 시나리오는 `load-test/k6/`에 있습니다.
- Rate Limit(Bucket4j)의 버킷 용량·refill 값은 `rate-limit.*` 설정으로 조정합니다.

## AI 협업

Claude Code 에이전트·스킬로 이슈부터 PR까지 진행합니다.

| 단계 | 스킬·에이전트 |
|------|---------------|
| 계획 | `/issue`, `/plan-issue`, `/read-spec` |
| 구현 | 메인 세션에서 클래스 단위로 구현 |
| 테스트 | [`write-tests`](.claude/agents/write-tests.md) 에이전트 |
| 리뷰 | `/be-review`, [`security-reviewer`](.claude/agents/security-reviewer.md) 에이전트(auth 변경 시), `/simplify` |
| PR | `/commit`, `/pr`, `/sync-docs` |

에이전트 두 개는 이 레포의 [`.claude/agents/`](.claude/agents/)에 있고, 스킬은 작성자의 전역 Claude Code 스킬(`/simplify`는 기본 제공)이라 레포에 포함되어 있지 않습니다. 작업 흐름, 병렬 실행 규칙, 훅, 리뷰 체크리스트는 [`CLAUDE.md`](CLAUDE.md)와 [`.claude/`](.claude/)에 있습니다.

**사용 플러그인**: [Ponytail](https://github.com/DietrichGebert/ponytail) — 가장 단순한 해법을 쓰도록 하는 모드. [`.claude/settings.json`](.claude/settings.json)에서 적용 중입니다.

**레포 간 작업**: 여러 레포에 걸친 변경은 Specification 레포의 조율 세션이 G0(기획)·G1(계약)·G2(결과)·G3(배포) 게이트로 진행하고, 레포별 구현·리뷰·PR은 워크트리마다 분리된 워커가 맡습니다. 이 레포의 [`orca.yaml`](orca.yaml)이 워커 워크트리의 환경(`.env`)을 준비합니다.

## 관련 레포지토리

| 레포 | 설명 |
|------|------|
| [Frontend](https://github.com/Cominggg/Frontend) | 웹 클라이언트 |
| [App](https://github.com/Cominggg/App) | 모바일 앱 |
| [Data](https://github.com/Cominggg/Data) | Python 데이터 파이프라인 (KOPIS·MusicBrainz·setlist.fm) |
| [Specification](https://github.com/Cominggg/Specification) | ERD, API 명세, 인증 정책 |

---

## License

이 프로젝트는 [MIT License](LICENSE)를 따릅니다.

## Contact

| 채널 | 링크 |
|------|------|
| GitHub | [You-Hyuk](https://github.com/You-Hyuk) |
| Email | dbgur3315@gmail.com |
| Blog | [velog.io/@youhyuk_](https://velog.io/@youhyuk_/posts) |
