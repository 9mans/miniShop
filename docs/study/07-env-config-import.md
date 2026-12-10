# `spring.config.import`로 `.env` 읽기: 비밀 값을 git 밖에 두고 같이 쓰기

- 기준: `main` (PR #18 머지 커밋 `e80e4ff`, 이슈 #17). Spring Boot 4.2.0, Docker Compose v5.8.1
- 앞 주제: [05-docker-compose.md](05-docker-compose.md) 6장(Compose가 `.env`를 읽는 방법), [06-spring-profiles.md](06-spring-profiles.md)(어느 설정 파일이 읽히나)
- 이 문서는 `.env`의 **실제 값을 열어 보지 않고** 썼다 (CLAUDE.md 규칙 6: 비밀 값이 든 파일은 읽지 않는다). 확인은 키 이름이 같은 `.env.example`과, 값이 로그에 찍히지 않는 실행 결과로만 했다.

### 이 문서가 다루는 실제 코드

| 파일 | 줄 | 언제 들어왔나 |
|---|---|---|
| `order-service/src/main/resources/application-local.yaml` | 2~3 (`spring.config.import`), 5~7 (`${MYSQL_...}`) | PR #18 |
| `.env.example` | 1~13 (전체) | PR #18 |
| `docker-compose.yml` | 6~10 (`environment`) | PR #18 |
| `.gitignore` | 8~9 (`.env`) | PR #18 이전 |

### 이유를 어디서 가져왔나

- [구현 결정 기록 common.md](../design/decisions/common.md) 2번째 항목 "로컬 비밀 값은 루트 `.env` 하나를 Docker Compose와 스프링이 함께 읽는다": 고민한 것, 고른 방법과 고르지 않은 방법 4개, 얻는 것과 잃는 것(실제로 겪은 IntelliJ 문제 포함), 다시 볼 때
- 이슈 #17 할 일: "DB 비밀번호는 git에 올라가는 파일에 적지 않는다. `.env`(이미 `.gitignore`에 있음)에 두고, 키 이름과 설명만 담은 `.env.example`을 커밋한다" (2차 리뷰 P2-7)

이 문서에서 "확인함"은 2026-12-10에 이 컴퓨터에서 실제로 실행해 본 결과다 (11장에 명령이 있다). 일부러 틀린 값을 넣는 실험은 **레포 밖 임시 폴더의 가짜 파일**로 했다.

## 목차

0. 한눈에 보기
1. 풀려는 문제: 비밀번호를 git에 올리지 않기
2. 환경 변수와 `.env` 파일
3. 우리 코드 읽기
4. `optional:file:../.env[.properties]` 한 조각씩
5. `../`는 "실행한 폴더" 기준이다
6. `${MYSQL_USER}`: 자리 표시자
7. properties 문법의 함정: 따옴표와 줄 끝 주석
8. 우선순위: 같은 키가 여러 곳에 있으면
9. 우리 프로젝트가 고른 방법과 이유
10. 테스트와 CI에서는
11. 직접 해 보기
12. 자주 헷갈리는 점

---

## 0. 한눈에 보기

```mermaid
flowchart LR
    ex[".env.example<br/>(키 이름과 설명, git에 올림)"] -->|"복사해서 값 채우기"| env[".env<br/>(실제 비밀번호, git에 안 올림)"]
    env -->|"같은 폴더라 자동으로 읽음"| compose["docker-compose.yml<br/>${MYSQL_USER} 등"]
    env -->|"spring.config.import로 직접 읽음"| spring["application-local.yaml<br/>${MYSQL_USER} 등"]
    compose -->|"처음 띄울 때 계정 생성"| mysql[("MySQL 컨테이너")]
    spring -->|"그 계정으로 접속"| mysql
```

- `.env` **한 파일**을 Docker Compose와 스프링(order-service)이 **같이** 읽는다.
- Compose는 `.env`를 **저절로** 읽지만, 스프링은 **`spring.config.import` 한 줄로 시켜야** 읽는다.
- 같은 키(`MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`)를 쓰니, Compose가 만든 계정과 서버가 접속하는 계정이 어긋나지 않는다.

---

## 1. 풀려는 문제: 비밀번호를 git에 올리지 않기

order-service가 MySQL에 접속하려면 DB 이름, 계정, **비밀번호**가 필요하다. 가장 쉬운 방법은 `application-local.yaml`에 그대로 적는 것이다.

```yaml
# [설명용] 이렇게 하지 않았다
spring:
  datasource:
    password: mypassword123
```

- git에 올라가는 파일이라 비밀번호가 **GitHub에 영원히 남는다.** 나중에 지워도 커밋 기록에 남는다.
- 이슈 #17 조건: "DB 비밀번호는 git에 올라가는 파일에 적지 않는다."
- common.md도 이 방법을 "가장 간단하고 실무에서도 흔하다"고 인정하면서, 이슈 조건에 어긋나서 고르지 않았다 (9장).

그러면 비밀번호를 **git이 모르는 파일**에 두고, 설정 파일은 그 **이름만** 가리키게 하면 된다. 그 파일이 `.env`다.

---

## 2. 환경 변수와 `.env` 파일

### 환경 변수

**환경 변수**는 프로그램을 실행할 때 바깥(운영체제, 터미널)에서 넘겨주는 `이름=값` 쌍이다 ([05-docker-compose.md](05-docker-compose.md) 6장). 터미널에서는 이렇게 넣는다.

```bash
export MYSQL_USER=minishop
```

- `export`: 이 터미널에서 실행하는 프로그램들에 환경 변수를 넘긴다. 그 **터미널 창을 닫으면 사라진다.**
- 운영 서버에서는 보통 이 방식(환경 변수)으로 비밀 값을 넘긴다. 코드와 설정 파일에는 이름만 남는다.

### `.env` 파일

매번 `export`를 치기 번거로우니, `이름=값`을 한 줄씩 적어 둔 파일이 **`.env`** 다. 파일 이름이 `.`으로 시작해서 Mac Finder와 `ls`에서 기본으로 숨겨진다.

| 파일 | 내용 | git |
|---|---|---|
| `.env.example` | **키 이름과 설명만.** 비밀번호 칸은 비어 있다 | 올린다 (새로 온 사람이 무엇을 채울지 알 수 있게) |
| `.env` | `.env.example`을 복사해 **실제 값을 채운 것** | **안 올린다.** `.gitignore` 9줄에 `.env`가 있다 |

- **`.gitignore`**: git이 **아예 모른 척할** 파일 목록이다. 여기 적힌 파일은 `git status`에도 안 나오고 `git add .`를 해도 안 올라간다. 이슈 #17 완료 조건: "`git status`에 `.env`가 나오지 않고, `.env.example`은 커밋됐다."
- 중요한 점: `.env`는 **스프링이나 자바의 기능이 아니다.** 여러 도구가 "이런 모양의 파일을 읽어 주는" 관례일 뿐이다. 그래서 도구마다 **읽어 주는지, 어떻게 읽는지가 다르다** (7장).
  - Docker Compose: 같은 폴더의 `.env`를 **자동으로** 읽는다 (common.md).
  - 스프링 부트: `.env`를 **저절로 읽지 않는다** (common.md). 그래서 3장의 한 줄이 필요하다.

---

## 3. 우리 코드 읽기

### `.env.example` (전체, 레포 맨 위)

```properties
# docker-compose.yml 과 order-service가 함께 읽는 값
# 사용법: 이 파일을 복사해 .env를 만들고 빈 값을 채운다. .env는 git에 올리지 않는다.
# 주의: 값을 따옴표로 감싸지 않는다. 줄 끝에 주석을 붙이지 않는다.     ← 이유는 7장

# mysql 관리자 계정 비밀번호, 서버는 이 계정으로 접속하지 않는다.
MYSQL_ROOT_PASSWORD=

# 서버가 쓸 데이터베이스 이름
MYSQL_DATABASE=minishop

# 서버가 접속할 게정 이름과 비밀번호 이름에는 root를 쓸 수 없다
MYSQL_USER=minishop
MYSQL_PASSWORD=
```

- `MYSQL_ROOT_PASSWORD`는 **Compose만** 쓴다 (MySQL 관리자 계정). 서버는 이 계정으로 접속하지 않는다.
- 나머지 셋은 **Compose와 스프링이 둘 다** 쓴다.

### `application-local.yaml` (`local` 프로필일 때만 읽는 파일, [06-spring-profiles.md](06-spring-profiles.md))

`order-service/src/main/resources/application-local.yaml:1-7`

```yaml
spring:
  config:
    import: optional:file:../.env[.properties]        # 3줄: .env를 설정 파일로 읽어 오라 → 4장
  datasource:
    url: jdbc:mysql://localhost:3306/${MYSQL_DATABASE}?connectionTimeZone=Asia/Seoul   # 5줄 → 6장
    username: ${MYSQL_USER}                           # 6줄
    password: ${MYSQL_PASSWORD}                       # 7줄
```

- 3줄이 `.env`를 읽어 오고, 5~7줄의 `${...}`가 거기서 읽은 값으로 채워진다.
- 비밀번호 **값**은 이 파일 어디에도 없다. **이름**(`MYSQL_PASSWORD`)만 있다. 그래서 git에 올려도 된다.

### `docker-compose.yml`의 같은 키 (6~10줄)

```yaml
    environment:
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD}
      MYSQL_DATABASE: ${MYSQL_DATABASE}
      MYSQL_USER: ${MYSQL_USER}
      MYSQL_PASSWORD: ${MYSQL_PASSWORD}
```

`${...}` 모양은 같지만, 이쪽은 **Compose가** 채운다 ([05-docker-compose.md](05-docker-compose.md) 6장). 같은 `.env`의 같은 키를 읽으니 둘의 값이 같다.

---

## 4. `optional:file:../.env[.properties]` 한 조각씩

```
spring.config.import:  optional:  file:  ../.env  [.properties]
                         ①         ②      ③         ④
```

| 조각 | 뜻 | 없으면 (확인함) |
|---|---|---|
| `spring.config.import` | "이 파일도 **추가 설정 파일**로 읽어 와라." 읽은 값은 Environment([06-spring-profiles-qna.md](06-spring-profiles-qna.md) Q1)에 더해진다 | `.env`를 읽지 않는다. 스프링은 `.env`를 저절로 읽지 않으니 `${MYSQL_USER}`를 채울 값이 없다 |
| ① `optional:` | 파일이 **없어도 오류 내지 말고 건너뛰어라** | 파일이 없으면 서버가 **시작하자마자 멈춘다** (아래) |
| ② `file:` | 파일 시스템(내 컴퓨터의 폴더)에서 찾아라. `classpath:`라고 쓰면 jar 안(`src/main/resources`)에서 찾는다 | |
| ③ `../.env` | 경로. `..`은 "한 단계 위 폴더". **실행한 폴더 기준**이다 → 5장 | |
| ④ `[.properties]` | "확장자가 없어도 **properties 형식**(`이름=값` 한 줄씩)으로 읽어라" | 스프링이 어떻게 읽을지 몰라 **멈춘다** (아래) |

### ① `optional:`을 빼면 (확인함)

가짜 경로로 `optional:` 없이 import 해 봤다 (11장 명령 B).

```
APPLICATION FAILED TO START

Description:
Config data resource 'file [no-such.env]' via location 'file:./no-such.env[.properties]' does not exist

Action:
Check that the value 'file:./no-such.env[.properties]' is correct, or prefix it with 'optional:'
```

- 뜻: "그 파일이 없다. 경로가 맞는지 보거나, 앞에 `optional:`을 붙여라."
- common.md가 `optional:`을 붙인 이유: "`.env`가 없는 **운영과 CI에서는 건너뛰고 환경 변수를 쓴다**." 운영 서버와 GitHub Actions에는 `.env` 파일이 없다. `optional:`이 없으면 거기서 서버가 아예 안 뜬다.
- 대가(common.md "잃는 것"): "`.env`를 못 찾아도 시작 단계에서는 오류가 나지 않고, **DB 접속 단계에서야** 실패한다." 그래서 원인을 찾기 어렵다 (5장의 실제 사례).

### ④ `[.properties]`를 빼면 (확인함)

레포 밖 임시 폴더에 가짜 `demo.env`를 만들어 `[.properties]` 없이 import 해 봤다 (11장 명령 C).

```
java.lang.IllegalStateException: Unable to load config data from 'file:/.../demo.env'
Caused by: java.lang.IllegalStateException: File extension is not known to any PropertySourceLoader. ...
```

- 뜻: "`.env`라는 확장자는 처음 본다. 어떤 형식으로 읽어야 할지 모르겠다."
- 스프링은 **확장자**로 형식을 고른다 (`.yaml`이면 YAML, `.properties`면 properties). `.env`는 둘 다 아니라서 `[.properties]`로 "properties처럼 읽어라"고 알려 준다.
- `.env`의 `이름=값` 한 줄씩 모양이 properties 형식과 같아서 이 방법이 통한다. 단, **완전히 같지는 않다** → 7장.

### 덤: 로그에 보이는 `.env-local`

12월 9일 trace 로그([06-spring-profiles.md](06-spring-profiles.md) 12장 명령)에 이런 줄이 있었다 (확인함).

```
Skipping missing resource file:../.env-local
...
Loaded resource file [../.env] from location optional:file:../.env[.properties]
```

- 스프링은 import한 파일도 **프로필별 버전**(`{이름}-{프로필}`)이 있는지 먼저 찾아본다. `local` 프로필이라 `../.env-local`을 찾았고, 없으니 건너뛰었다(`Skipping missing resource`).
- 그다음 `../.env`를 찾아 읽었다(`Loaded resource`). 우리는 `.env-local`을 쓰지 않으니 신경 쓰지 않아도 되는 줄이다.

---

## 5. `../`는 "실행한 폴더" 기준이다

### 작업 폴더(working directory)

프로그램은 실행될 때 **"지금 내가 있는 폴더"** 를 하나 갖는다. 이것을 **작업 폴더**(working directory)라고 한다. `file:../.env` 같은 상대 경로는 **설정 파일이 있는 곳이 아니라, 이 작업 폴더 기준**으로 계산된다.

```
Developer/
├── .env              ← (3) 작업 폴더가 miniShop/이면 ../.env는 여기를 가리킨다 (없음)
└── miniShop/         ← 레포 맨 위
    ├── .env          ← (1) 찾아야 할 파일
    ├── docker-compose.yml
    └── order-service/    ← (2) 작업 폴더가 여기면 ../.env = miniShop/.env  ✅
        └── src/main/resources/application-local.yaml
```

| 실행 방법 | 작업 폴더 | `../.env`가 가리키는 곳 |
|---|---|---|
| `order-service` 폴더에서 `./gradlew bootRun` | `order-service/` (Gradle이 그 프로젝트 폴더로 정한다) | `miniShop/.env` ✅ (확인함: trace 로그 `Loaded resource file [../.env]`) |
| IntelliJ ▶, Working directory = `$MODULE_WORKING_DIR$` | `order-service/` | `miniShop/.env` ✅ |
| IntelliJ ▶, Working directory = 레포 맨 위 | `miniShop/` | `Developer/.env` ❌ (없음) |

### 실제로 겪은 문제 (common.md "잃는 것")

> 실제로 IntelliJ 실행 설정의 Working directory가 레포 맨 위 폴더일 때 `../.env`가 `Developer/.env`를 가리켜서 `Access denied for user '${MYSQL_USER}'`가 났다. Working directory를 `$MODULE_WORKING_DIR$`(order-service 폴더)로 바꿔 해결했다.

이 한 사건에 이 문서의 내용이 다 들어 있다.
1. 작업 폴더가 달라서 `../.env`가 엉뚱한 곳을 가리켰다 (5장).
2. `optional:`이라 파일이 없어도 오류 없이 넘어갔다 (4장 ①).
3. 그래서 `${MYSQL_USER}`를 채울 값이 없었고, 글자 그대로 `${MYSQL_USER}`가 계정 이름으로 쓰였다 (6장).
4. MySQL은 `${MYSQL_USER}`라는 계정을 모르니 접속을 거부했다. **시작이 아니라 DB 접속 단계에서야** 실패했다.

- `$MODULE_WORKING_DIR$`: IntelliJ가 채워 주는 변수로, "그 모듈(여기서는 order-service)의 폴더"라는 뜻이다.
- common.md는 이것을 "`../.env`가 실행 위치 기준이라, 다른 폴더에서 실행하면 못 찾는다"는 단점으로 받아들이고 골랐다 (9장).

---

## 6. `${MYSQL_USER}`: 자리 표시자

### 어떻게 채워지나

`${이름}`은 "**이 자리에 Environment에서 그 이름으로 찾은 값을 넣어라**"는 **자리 표시자**(placeholder)다.

```
application-local.yaml    username: ${MYSQL_USER}
                                      │  Environment에서 "MYSQL_USER"를 찾는다
                                      ▼
.env (import로 읽음)        MYSQL_USER=minishop
                                      │
                                      ▼
DataSource 빈              username = "minishop"
```

- `.env`를 import 하면 `.env`의 각 줄이 Environment에 `MYSQL_USER` 같은 **설정 키**로 들어간다. 그래서 `${MYSQL_USER}`가 찾을 수 있다.
- 값을 채우는 때는 DataSource 빈을 만들며 `spring.datasource.username`을 꺼낼 때다 ([06-spring-profiles-qna.md](06-spring-profiles-qna.md) Q1 "⑤에서 DataSource가 값을 꺼내는 방법").
- `${...}` 안의 이름은 **어느 출처든** 상관없다. `.env`에서 와도 되고, 운영체제 환경 변수에서 와도 된다 → 8장. 운영에서는 `.env` 없이 환경 변수 `MYSQL_USER`만 넘기면 같은 yaml이 그대로 동작한다 (common.md "얻는 것").

### 못 찾으면: 글자 그대로 남는다

- 찾을 값이 없으면 스프링은 오류를 내지 않고 **`${MYSQL_USER}`라는 글자를 그대로** 값으로 쓴다.
- 5장의 사례가 그것이다: `Access denied for user '${MYSQL_USER}'` — 계정 이름 자리에 `${MYSQL_USER}`라는 글자가 그대로 들어갔다.
- 그래서 오류 메시지에 `${`가 보이면 "**값을 못 찾았다** → `.env`를 읽었나, 키 이름이 맞나"부터 본다.

### 기본값 문법 (우리는 쓰지 않음)

`${MYSQL_DATABASE:minishop}`처럼 `:` 뒤에 기본값을 적으면 "못 찾으면 이 값을 써라"가 된다. 우리 코드는 쓰지 않는다. 기본값 없이 비워 두면 못 찾았을 때 위처럼 `${...}`가 드러나서 알아채기 쉽다.

---

## 7. properties 문법의 함정: 따옴표와 줄 끝 주석

`.env.example` 3줄: "값을 따옴표로 감싸지 않는다. 줄 끝에 주석을 붙이지 않는다." 왜일까? common.md "단점": "properties 문법으로 읽어서 값에 따옴표나 줄 끝 주석을 쓸 수 없다."

**같은 `.env`를 Compose와 스프링이 다르게 읽기 때문이다.** 레포 밖 임시 폴더에 가짜 값으로 둘 다 실험했다 (확인함, 11장 명령 E).

| `.env`에 적은 줄 | Docker Compose가 읽은 값 | 스프링(properties 형식)이 읽은 값 |
|---|---|---|
| `A="quoted"` | `quoted` (따옴표를 벗긴다) | `"quoted"` (**따옴표까지 값**) |
| `B=plain # note` | `plain` (뒤 주석을 버린다) | `plain # note` (**주석까지 값**) |

- properties 형식에서 `#`은 **줄 맨 앞**에 있을 때만 주석이다. 줄 중간의 `#`은 그냥 글자다. 따옴표도 그냥 글자다.
- 만약 `.env`에 `MYSQL_PASSWORD="abc"`라고 쓰면:
  - Compose는 비밀번호 `abc`로 MySQL 계정을 만든다.
  - 스프링은 비밀번호 `"abc"`(따옴표 포함 5글자)로 접속한다.
  - → **비밀번호가 다르다**며 접속 거부. `.env` 파일만 보면 맞아 보여서 원인을 찾기 어렵다.
- 그래서 **둘이 똑같이 읽는 모양**(따옴표 없이, 주석은 줄 맨 앞에만)으로만 쓰기로 `.env.example`에 적어 둔 것이다.

---

## 8. 우선순위: 같은 키가 여러 곳에 있으면

[06-spring-profiles-qna.md](06-spring-profiles-qna.md) Q1에서 "Environment는 출처를 우선순위대로 쌓아 둔 목록, 위에서부터 찾아 처음 찾은 값을 쓴다"고 했다. 우리 프로젝트에 해당하는 출처만 위에서부터 적으면 이렇다.

```
위가 이긴다
 1. 실행 인자              --spring.profiles.active=prod  (06 문서 5장에서 확인)
 2. 운영체제 환경 변수       export MYSQL_DATABASE=...      (아래 실험 A)
 3. .env                  application-local.yaml이 import 한 파일   (아래 실험 D)
 4. application-local.yaml  local 프로필 파일
 5. application.yaml        공통 파일
```

### 실험 A: 환경 변수가 `.env`를 이긴다 (확인함)

`.env`의 `MYSQL_DATABASE`는 그대로 두고, 실행할 때 환경 변수로 다른 DB 이름을 줬다 (11장 명령 A).

```bash
MYSQL_DATABASE=nope_db ./gradlew bootRun --args='--spring.main.web-application-type=none'
```

결과:

```
Caused by: java.sql.SQLSyntaxErrorException: Access denied for user 'minishop'@'%' to database 'nope_db'
```

- DB 이름은 **환경 변수 값(`nope_db`)** 이 쓰였다. `.env` 값을 이겼다.
- 계정은 여전히 `.env`의 `minishop`이다. 환경 변수로 준 건 DB 이름뿐이라, 나머지는 `.env`에서 왔다. **키마다 따로** 우선순위를 따진다.
- common.md "잃는 것"이 바로 이것이다: "예전에 터미널에서 `export`해 둔 같은 이름의 환경 변수가 남아 있으면, `.env`보다 그 값이 이긴다. `.env`가 맞는데 접속이 거부되면 이것을 의심한다."
- 반대로 이 성질 덕분에 "운영에서는 `.env` 없이 같은 이름의 환경 변수만 넘기면 같은 yaml이 그대로 동작한다" (common.md "얻는 것").

### 실험 D: import 한 파일이 import 시킨 파일을 이긴다 (확인함)

우리 코드에는 `.env`와 `application-local.yaml`에 **같은 키가 없어서** 직접 부딪힐 일이 없다. 규칙만 확인하려고 레포 밖 임시 폴더에 가짜 파일 두 개를 만들었다 (11장 명령 D).

```
t.yaml          spring.application.name: from-t-yaml
                spring.config.import: file:.../u.properties     ← t가 u를 import
u.properties    spring.application.name=from-u-imported
```

결과: 로그의 서버 이름 칸이 `[from-u-imported]`로 찍혔다. **import 된 쪽(u)이 import 시킨 쪽(t)을 이겼다.** 우리 코드에 대입하면 `.env`(import 된 쪽)가 `application-local.yaml`(import 시킨 쪽)보다 위다.

> 전체 목록(JVM 옵션 `-D...`, jar 밖의 설정 파일 등 더 많은 출처)은 Spring Boot 공식 문서 "Externalized Configuration"에 있다. 위는 그중 **우리 프로젝트에 나오는 것만** 직접 확인한 것이다.

---

## 9. 우리 프로젝트가 고른 방법과 이유

근거: [common.md](../design/decisions/common.md) 2번째 항목.

### 고민한 것

"DB 비밀번호를 git에 올라가는 파일에 적지 않으려면 어디에 두고 어떻게 읽어야 하나? Docker Compose는 같은 폴더의 `.env`를 자동으로 읽지만, 스프링은 `.env`를 저절로 읽지 않는다." (2차 리뷰 P2-7)

### 고른 방법과 고르지 않은 방법

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| 스프링이 `.env`를 직접 읽기 (`spring.config.import: optional:file:../.env[.properties]`, local 프로필에만) | 값이 `.env` 한 곳에만 있다. 새 의존성이 없다. `optional:`이라 `.env`가 없는 운영과 CI에서는 건너뛰고 환경 변수를 쓴다 | `../.env`가 실행 위치 기준이라, 다른 폴더에서 실행하면 못 찾는다. properties 문법으로 읽어서 값에 따옴표나 줄 끝 주석을 쓸 수 없다 | **O** |
| 운영체제 환경 변수로 넘기기 (터미널 `export`, IntelliJ Environment variables) | 운영에서 쓰는 방식과 같다. 스프링 설정에 파일 경로가 들어가지 않는다 | 터미널마다, IntelliJ에 따로 넣어야 한다. 같은 값이 `.env`와 IntelliJ 두 곳에 생겨 하나만 바꾸면 어긋난다 | X |
| `spring-dotenv` 라이브러리 | `.env`를 자동으로 읽어 준다 | 새 의존성이라 근거 ADR이 필요하다. 설정 한 줄로 되는 일에 라이브러리는 과하다 | X |
| `application-local.yaml`에 비밀번호를 직접 적기 | 가장 간단하고 실무에서도 흔하다 | 이슈 조건("git에 올라가는 파일에 비밀번호를 적지 않는다")에 어긋난다 | X |

- 첫 번째 방법의 단점 두 개가 이 문서 5장(실행 위치)과 7장(따옴표, 주석)이다.
- "local 프로필에만": import 줄이 `application.yaml`(공통)이 아니라 `application-local.yaml`에 있다. 그래서 `prod`로 띄우면 `.env`를 찾지도 않는다 ([06-spring-profiles.md](06-spring-profiles.md) 5장).
- "새 의존성이 없다": CLAUDE.md 개발 원칙상 새 의존성은 근거 ADR이 있어야 들어온다. 한 줄 설정으로 되니 라이브러리를 들이지 않았다.

### 얻는 것 / 잃는 것 (common.md)

- **얻는 것:** `.env.example`을 복사해 비밀번호만 채우면 Compose와 서버가 같은 값을 쓴다. DB 이름과 계정도 같은 키를 써서, Compose가 만든 DB와 서버가 찾는 DB가 어긋나지 않는다.
- **얻는 것:** 운영체제 환경 변수는 설정 파일보다 우선순위가 높다. 운영에서는 `.env` 없이 같은 이름의 환경 변수만 넘기면 같은 yaml이 그대로 동작한다 (8장 실험 A).
- **잃는 것:** `optional:`이라 `.env`를 못 찾아도 시작 단계에서는 오류가 나지 않고, DB 접속 단계에서야 실패한다 (5장의 IntelliJ 사례).
- **잃는 것:** 예전에 `export`해 둔 같은 이름의 환경 변수가 남아 있으면 `.env`보다 그 값이 이긴다 (8장 실험 A).

### 다시 볼 때 (common.md)

- 서버를 Docker 이미지로 만들 때: 그때는 Compose의 `env_file`이나 환경 변수로 넘기고, 이 import 줄은 local 프로필에만 남는다.
- 비밀 값이 많아지거나 운영 서버가 생길 때: 비밀 값 관리 도구 도입을 0번 세션에 ADR로 요청한다.

---

## 10. 테스트와 CI에서는

### 로컬 테스트 (`./gradlew test`)

- 테스트도 `local` 프로필로 뜬다 ([06-spring-profiles.md](06-spring-profiles.md) 8장). 그래서 `.env` import도 일어난다. Gradle 테스트의 작업 폴더도 `order-service/`라서 `../.env`를 찾는다.
- 하지만 DB 접속 정보는 `@ServiceConnection`이 테스트용 MySQL의 값으로 **덮어쓴다.** 그래서 `.env`의 계정은 테스트에서 실제로 쓰이지 않는다.

### CI (GitHub Actions, 다음 이슈)

- CI 서버에는 `.env`가 없다. `optional:`이라 import는 건너뛴다 (common.md: "운영과 CI에서는 건너뛰고 환경 변수를 쓴다").
- 그러면 `${MYSQL_USER}` 같은 자리 표시자는 값을 못 찾아 글자 그대로 남는다(6장). 하지만 테스트에서는 `@ServiceConnection`이 DB 접속 정보를 덮어쓰니 문제가 없을 것으로 **예상한다.**
- **확인하지 않았다.** CI가 아직 없다. CI 이슈가 머지되면 실제 CI 로그로 확인하고 이 장을 덧붙인다.

---

## 11. 직접 해 보기

모두 `order-service` 폴더에서 실행한다. Docker의 MySQL이 `healthy`여야 한다 ([05-docker-compose.md](05-docker-compose.md) 10장). `--spring.main.web-application-type=none`은 웹 서버 없이 띄워서 시작이 끝나면 스스로 종료하게 하는 옵션이다 ([06-spring-profiles.md](06-spring-profiles.md) 12장).

### A. 환경 변수가 `.env`를 이기는지 보기

```bash
MYSQL_DATABASE=nope_db ./gradlew bootRun --args='--spring.main.web-application-type=none'
```

- 명령 앞의 `MYSQL_DATABASE=nope_db`: **이 명령 한 번에만** 환경 변수를 넘긴다. `export`와 달리 터미널에 남지 않는다.
- 결과 (확인함): `Access denied for user 'minishop'@'%' to database 'nope_db'`로 멈춘다. 없는 DB 이름이라 **정상적인 실패**다. DB 이름은 환경 변수, 계정은 `.env`에서 왔다는 걸 보여 준다.

### B. `optional:`이 없으면 어떻게 되는지 보기

```bash
./gradlew bootRun --args='--spring.main.web-application-type=none --spring.config.import=file:./no-such.env[.properties]'
```

- `--spring.config.import=...`: 실행 인자로 import를 **하나 더** 시킨다. 일부러 없는 파일(`no-such.env`)을 `optional:` 없이 가리켰다. 우리 yaml의 import 줄은 그대로 동작한다.
- 결과 (확인함): `APPLICATION FAILED TO START` → `Config data resource 'file [no-such.env]' ... does not exist` → `Action: ... or prefix it with 'optional:'`.

### C. `[.properties]`가 없으면 어떻게 되는지 보기 (임시 파일 필요)

레포 밖 임시 폴더에 가짜 파일을 만들고 import 한다. 레포 안에 만들지 않는다.

```bash
mkdir -p /tmp/env-demo && printf 'DEMO_KEY=1\n' > /tmp/env-demo/demo.env
```

- `mkdir -p`: 폴더를 만든다. `-p`는 이미 있어도 오류 내지 말라는 옵션.
- `printf '...' > 파일`: 글자를 그 파일에 쓴다. `\n`은 줄 바꿈.

```bash
./gradlew bootRun --args='--spring.main.web-application-type=none --spring.config.import=file:/tmp/env-demo/demo.env'
```

- 결과 (확인함, 같은 내용의 파일을 다른 임시 폴더에 두고 실행): `File extension is not known to any PropertySourceLoader`로 멈춘다. 끝에 `[.properties]`를 붙이면 뜬다.

### D. import 된 파일이 이기는지 보기 (임시 파일 필요)

```bash
printf 'spring.application.name: from-t-yaml\nspring.config.import: file:/tmp/env-demo/u.properties\n' > /tmp/env-demo/t.yaml
printf 'spring.application.name=from-u-imported\n' > /tmp/env-demo/u.properties
./gradlew bootRun --args='--spring.main.web-application-type=none --spring.config.import=file:/tmp/env-demo/t.yaml'
```

- 결과 (확인함): 로그의 서버 이름 칸이 `--- [from-u-imported]`로 찍힌다. 평소에는 `--- [order-service]`다.

### E. 따옴표와 주석을 Compose와 스프링이 다르게 읽는지 보기 (임시 파일 필요)

스프링 쪽:

```bash
printf 'spring.application.name="quoted"\n' > /tmp/env-demo/q.env
./gradlew bootRun --args='--spring.main.web-application-type=none --spring.config.import=file:/tmp/env-demo/q.env[.properties]'
```

- 결과 (확인함): 서버 이름 칸이 `--- ["quoted"]`로, **따옴표까지** 찍힌다. `plain # note`로 바꾸면 `--- [plain # note]`로 주석까지 찍힌다.

Compose 쪽은 가짜 `compose.yaml`과 가짜 `.env`가 있는 임시 폴더에서 `docker compose config`(Compose가 `${...}`를 채운 결과를 보여 주는 명령)로 확인했다. 결과: `A: quoted`, `B: plain`. **우리 레포 폴더에서 `docker compose config`를 치면 진짜 비밀번호가 화면에 찍히니 하지 않는다.**

다 해 봤으면 임시 폴더를 지운다.

```bash
rm -r /tmp/env-demo
```

- `rm -r`: 폴더와 그 안의 파일을 지운다. 되돌릴 수 없으니 경로를 꼭 확인한다.

---

## 12. 자주 헷갈리는 점

- **스프링 부트는 `.env`를 자동으로 읽나?** → 아니다. Compose는 자동으로 읽지만 스프링은 `spring.config.import`로 시켜야 읽는다 (2장).
- **오류 메시지에 `${MYSQL_USER}`가 그대로 보인다.** → 값을 못 찾았다. `.env`를 읽었는지(작업 폴더, 5장), 키 이름이 맞는지 본다 (6장).
- **`.env`는 맞는데 `Access denied`가 난다.** → 세 가지를 의심한다.
  1. 예전에 `export`해 둔 같은 이름의 환경 변수가 남아 있다 (8장 실험 A). 새 터미널을 열거나 `unset MYSQL_PASSWORD`로 지운다(`unset`: 그 터미널의 환경 변수를 지우는 명령).
  2. 값에 따옴표나 줄 끝 주석이 있다 (7장).
  3. MySQL 컨테이너를 처음 만든 뒤에 `.env` 비밀번호를 바꿨다. 계정은 볼륨이 빌 때 처음 한 번만 만들어진다 ([05-docker-compose.md](05-docker-compose.md) 6장).
- **`optional:`이면 안전한 거 아닌가?** → 시작은 안전하지만, 파일을 못 찾아도 조용히 넘어가서 **나중에(DB 접속 때) 엉뚱한 오류**로 나타난다 (4장, 5장).
- **`../.env`는 `application-local.yaml` 기준 위 폴더인가?** → 아니다. **실행한 폴더**(작업 폴더) 기준이다 (5장).
- **`.env`를 `git add .`로 올려 버리지 않을까?** → `.gitignore`에 있어서 `git add .`를 해도 올라가지 않는다. 그래도 커밋 전 `git status`에 `.env`가 없는지 보는 습관을 들인다 (이슈 #17 완료 조건).
- **`docker compose config`로 값을 확인하면 되지 않나?** → 결과에 진짜 비밀번호가 찍힌다. 화면 공유나 채팅에 붙여 넣지 않도록 주의한다 (11장 E).
