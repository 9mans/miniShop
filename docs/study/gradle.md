# Gradle 기초: order-service의 `build.gradle` 읽기

- 기준: `main` (PR #14 머지 시점)의 `order-service/`. payment-service도 구조가 같다 (DB 관련 의존성만 없다).
- 확인 환경: Gradle 9.9.3 (Wrapper), JDK 21 (Temurin), Spring Boot 4.2.0
- 이 문서의 실행 결과는 2026-12-07에 order-service 폴더에서 직접 실행해 확인한 것이다.

### 이 문서가 다루는 실제 코드

| 파일 | 언제 들어왔나 |
|---|---|
| `order-service/build.gradle` (1~44줄 전체) | 프로젝트 생성 커밋 `e969ec5` (PR 없이 main에 직접). 7줄 `group`만 PR #5의 커밋 `2ed3ef5`에서 바뀜 |
| `order-service/settings.gradle` (1줄) | 커밋 `e969ec5` |
| `order-service/gradle/wrapper/gradle-wrapper.properties` (3줄 `distributionUrl`) | 커밋 `e969ec5` |
| `order-service/gradlew` (213줄 `-jar ".../gradle-wrapper.jar"`) | 커밋 `e969ec5` |

"왜 이렇게 정했나"의 근거 문서: [ADR-0006 모노레포, 서버별 빌드](../design/adr/0006-monorepo.md), [ADR-0007 기술 스택](../design/adr/0007-tech-stack.md) (6장 Gradle, "지금 `build.gradle`에 있는 의존성과 근거" 표). 기록에 이유가 없는 설정은 "생성 도구가 넣은 그대로"라고 밝히고, 그 설정이 **일반적으로** 하는 일만 설명한다.

## 목차

1. 컴파일: `.java` → `.class`
2. 클래스패스와 의존성
3. Gradle이 하는 일: 빌드와 태스크
4. `./gradlew`: Gradle Wrapper
5. `settings.gradle`과 `build.gradle`
6. `build.gradle`은 Groovy 코드다 (문법 3가지)
7. `plugins`: 기능 추가하기
8. `group`, `version`, `description`
9. `java { toolchain }`: 어떤 JDK로 컴파일하나
10. `repositories`: 어디서 받아 오나
11. `dependencies`: 무엇을, 언제 쓰나
12. `tasks.named('test')`: JUnit 5로 테스트 실행
13. 자주 쓰는 명령어
14. 자주 헷갈리는 점

---

## 1. 컴파일: `.java` → `.class`

`.java` 파일은 **사람이 읽는 글**이다. 컴퓨터(JVM)는 이 글을 바로 실행하지 못한다. 그래서 먼저 번역한다.

```
 사람이 쓴 코드            컴파일러(javac)               JVM(java)
┌──────────────┐        ┌──────────────┐        ┌──────────────────┐
│ Hello.java   │ ─────▶ │  번역 + 검사  │ ─────▶ │ Hello.class 실행 │
│ (글자)       │        └──────────────┘        │ (바이트코드)      │
└──────────────┘          문법이 틀리면           └──────────────────┘
                          여기서 멈춤 = 컴파일 에러
```

- **javac**: Java 컴파일러. `.java`를 `.class`로 번역한다. JDK(Java 개발 도구 묶음)에 들어 있다.
- **바이트코드(bytecode)**: `.class` 파일 안의 내용. JVM이 읽는 명령어다.
- **JVM(Java Virtual Machine)**: `.class`를 실행하는 프로그램. OS마다 JVM이 따로 있어서 같은 `.class`를 어느 OS에서나 실행할 수 있다.
- **컴파일 에러**: 번역하다가 문법이나 타입이 맞지 않아 javac가 번역을 거부하는 것. IntelliJ의 빨간 줄이 이것이다. 실행하기 **전에** 실수를 잡아 준다.

직접 해 보기 (레포 밖의 빈 폴더에서):

```java
// Hello.java
public class Hello {
    public static void main(String[] args) {
        System.out.println("hello");
    }
}
```

```bash
javac Hello.java   # 컴파일. 정상이면 아무것도 안 나오고 Hello.class 가 생긴다
java Hello         # 실행. .class 는 붙이지 않는다. 정상이면 hello 출력
```

📚 [javac (Java 21)](https://docs.oracle.com/en/java/javase/21/docs/specs/man/javac.html), [java (Java 21)](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html)

## 2. 클래스패스와 의존성

실제 프로젝트는 Spring, JPA, Lombok 같은 **남이 만든 코드(라이브러리)** 를 같이 쓴다. 라이브러리는 `.class` 파일을 묶은 **`.jar` 파일**로 배포된다.

- **의존성(dependency)**: 내 코드가 쓰는 라이브러리. "내 코드가 이것에 의존한다"는 뜻.
- **Maven Central**: 전 세계 Java 라이브러리가 모여 있는 공용 저장소. 의존성을 추가하면 여기서 `.jar`를 받는다.
- **로컬 캐시**: 받은 `.jar`를 보관하는 내 컴퓨터의 폴더. Maven은 `~/.m2`, Gradle은 `~/.gradle/caches`. 한 번 받으면 다시 받지 않아서 두 번째 빌드부터 빠르다.
- **클래스패스(classpath)**: 컴파일하거나 실행할 때 **찾아볼 `.class`/`.jar` 위치 목록**.
  - 컴파일할 때 클래스패스에 Spring `.jar`가 있어야 `@SpringBootApplication`을 써도 컴파일 에러가 안 난다.
  - 없으면 `package org.springframework.boot does not exist`, `cannot find symbol`(그런 이름을 찾을 수 없음) 에러가 난다. 이 에러를 보면 "클래스패스에 `.jar`가 없구나"부터 의심한다.
  - 클래스패스는 **컴파일용**과 **실행용**이 따로 있다. 11장의 `implementation`, `compileOnly`, `runtimeOnly` 차이가 바로 여기서 나온다.

## 3. Gradle이 하는 일: 빌드와 태스크

`.java` 수백 개와 `.jar` 수십 개를 손으로 javac에 넣을 수는 없다. 이걸 자동으로 해 주는 게 **빌드 도구**다. Maven과 Gradle은 하는 일이 같고, 설정 파일 모양만 다르다.

| | Maven | Gradle |
|---|---|---|
| 설정 파일 | `pom.xml` (XML 태그) | `build.gradle` (Groovy 코드) |
| 의존성 한 줄 | `<dependency>` 태그 5줄 정도 | `implementation '...'` 1줄 |
| 받은 `.jar` 보관 위치 | `~/.m2` | `~/.gradle/caches` |
| Wrapper | `mvnw` | `gradlew` |

"빌드한다"는 아래 일을 순서대로 하는 것이다. Gradle은 각 단계를 **태스크(task, 작업)** 라고 부른다.

```
① 의존성 받기   dependencies 를 보고 Maven Central 에서 .jar 다운로드
      ↓
② 컴파일       src/main/java 의 .java → build/classes/java/main 의 .class     (태스크: compileJava)
      ↓
③ 테스트       src/test/java 를 컴파일하고 JUnit 으로 실행                     (태스크: test)
      ↓
④ 묶기         실행 가능한 .jar 하나로 → build/libs/                          (태스크: bootJar)

build = ②③④ 를 포함해 전부 순서대로 실행하는 태스크
```

실제 결과:

```
src/main/java/com/minishop/orderservice/OrderServiceApplication.java              ← 사람이 쓴 것
                          ↓ ./gradlew compileJava
build/classes/java/main/com/minishop/orderservice/OrderServiceApplication.class   ← JVM이 읽는 것
```

- Gradle이 만드는 결과물은 모두 **`build/` 폴더**에 생긴다.
- `build/`는 Git에 올리지 않는다(`.gitignore`). 언제든 다시 만들 수 있기 때문이다.

📚 [Gradle 기본 개념](https://docs.gradle.org/current/userguide/gradle_basics.html), [Java 프로젝트 빌드](https://docs.gradle.org/current/userguide/building_java_projects.html)

## 4. `./gradlew`: Gradle Wrapper

### 왜 필요한가

Gradle도 버전마다 동작이 다르다. 사람마다 설치한 버전이 다르면 같은 `build.gradle`이 누구는 되고 누구는 안 된다. CI 서버에는 아예 설치가 안 돼 있을 수도 있다. 그래서 **"이 프로젝트는 Gradle 몇 버전으로 빌드한다"를 프로젝트 안에 적어 두는 것**이 Wrapper(감싸는 것)다.

### 파일 4개 (모두 Git에 올린다)

```
order-service/
├── gradlew                          ← Mac/Linux용 실행 스크립트
├── gradlew.bat                      ← Windows용 실행 스크립트
└── gradle/wrapper/
    ├── gradle-wrapper.jar           ← Gradle을 받아 오고 실행하는 작은 프로그램
    └── gradle-wrapper.properties    ← 받을 버전이 적힌 설정
```

```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-9.9.3-bin.zip
```

### 동작 순서

```
./gradlew build
   │
   ├─ gradle-wrapper.jar 실행 (gradlew 스크립트 안: -jar ".../gradle-wrapper.jar")
   ├─ properties 를 읽음 → "9.9.3 이 필요하네"
   ├─ ~/.gradle/wrapper/dists/ 에 9.9.3 이 있나?
   │     없음 → 인터넷에서 받아서 저장 (처음 한 번만)
   │     있음 → 그대로 사용
   └─ Gradle 9.9.3 으로 build 태스크 실행 (의존성 받기 → 컴파일 → 테스트 → 묶기)
```

이 컴퓨터에는 Gradle이 설치돼 있지 않은데(`which gradle` → 없음), `./gradlew --version`은 `Gradle 9.9.3`으로 잘 동작했다. 설치 없이 빌드되는 것, 이게 Wrapper의 역할이다.

### `gradle-wrapper.jar`는 `.jar`인데 왜 Git에 올리나

- 기준은 "`.jar`냐 아니냐"가 아니라 **"다시 만들 수 있느냐"** 다.
- `build/` 안의 `.jar`: 빌드 **결과물**. Gradle로 언제든 다시 만든다 → 안 올린다.
- `gradle-wrapper.jar`: 빌드를 **시작하는 도구**. Gradle이 설치돼 있지 않으면 다시 만들 방법이 없다 → 올린다.
- 지우면 `./gradlew`가 `Error: Unable to access jarfile .../gradle-wrapper.jar`로 바로 실패한다.

### `./`는 왜 붙이나

- `./`는 **지금 폴더**라는 뜻이다. 터미널은 보안상 지금 폴더의 프로그램을 이름만으로 실행하지 않는다.
- `gradlew`는 `order-service/`, `payment-service/` 안에만 있다. 레포 맨 위(`miniShop/`)에서 `./gradlew`를 치면 `zsh: no such file or directory: ./gradlew` 에러가 난다.
- Gradle **본체**는 프로젝트가 아니라 `~/.gradle/wrapper/dists/`에 있다. 프로젝트 안에 있는 건 Wrapper 파일뿐이다.

📚 [Gradle Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)

## 5. `settings.gradle`과 `build.gradle`

| 파일 | 답하는 질문 | 비유 |
|---|---|---|
| `settings.gradle` | 이 빌드에 **어떤 프로젝트들이** 있나? 이름은? | 공사 현장 명단 |
| `build.gradle` | 그 프로젝트를 **어떻게** 빌드하나? (Java 버전, 의존성 등) | 각 건물의 설계도 |

Gradle은 `settings.gradle`을 **먼저** 읽고, 그다음 `build.gradle`을 읽는다. Spring Boot 버전, 의존성, Java 버전은 모두 `build.gradle`에서 바꾼다.

우리 `settings.gradle`은 한 줄이다.

```groovy
rootProject.name = 'order-service'
```

- 이 빌드의 맨 위 프로젝트 이름을 정한다. 빌드 결과 `.jar` 이름에 쓰인다 (`order-service-0.0.1-SNAPSHOT.jar`).
- 이 파일이 있는 폴더가 "빌드는 여기서부터"라는 표시가 된다.

### 한 줄뿐인 이유: 멀티 모듈을 쓰지 않아서 ([ADR-0006](../design/adr/0006-monorepo.md))

멀티 모듈이었다면 맨 위에 이런 파일이 있었을 것이다. **비교용 예시이고, 우리는 이렇게 하지 않는다.**

```groovy
// miniShop/settings.gradle (예시)
rootProject.name = 'miniShop'
include 'order-service', 'payment-service', 'common'   // 이 폴더들도 같은 빌드에 포함
```

```
멀티 모듈 (안 씀)                     우리 구조
miniShop/                            miniShop/
├── settings.gradle  ← 빌드 1개       ├── order-service/
├── gradlew                          │   ├── settings.gradle  ← 빌드 ①
├── order-service/build.gradle       │   ├── build.gradle
├── payment-service/build.gradle     │   └── gradlew
└── common/build.gradle              └── payment-service/
                                         ├── settings.gradle  ← 빌드 ②
                                         ├── build.gradle
                                         └── gradlew
```

- 장점: 두 서버가 서로 영향 없이 따로 빌드된다. 나중에 레포를 나누려면 폴더째 떼면 된다.
- 단점: Spring Boot 버전을 올리려면 `build.gradle` **두 군데**를 고쳐야 한다. 한쪽만 고치면 두 서버 버전이 어긋난다.
- `common` 모듈을 안 만든 이유: 공통 코드를 고치면 두 서버를 다 다시 배포해야 하고(코드로 묶임), 결제 서버를 "남의 서버"처럼 API 명세로만 맞추는 연습을 하려고, 그리고 Gradle 설정을 단순하게 두려고.

📚 [Settings 파일](https://docs.gradle.org/current/userguide/settings_file_basics.html), [Build 파일](https://docs.gradle.org/current/userguide/build_file_basics.html)

## 6. `build.gradle`은 Groovy 코드다 (문법 3가지)

`build.gradle`은 설정 목록이 아니라 **Groovy**(JVM에서 도는 언어, Java와 비슷하지만 더 짧게 쓴다)로 쓴 코드다. 아래 세 가지가 반복될 뿐이다.

| 문법 | 예 | 뜻 |
|---|---|---|
| ① 대입 | `group = 'com.minishop'` | 값 넣기. 작은따옴표 문자열 가능, 세미콜론 없음 |
| ② 괄호 생략 메서드 호출 | `implementation 'org...:spring-boot-starter-webmvc'` | `implementation('...')`과 **완전히 같다** |
| ③ `{ }` 블록 | `repositories { mavenCentral() }` | `repositories`라는 메서드에 `{ }` 안의 코드 덩어리(**클로저**: 나중에 실행할 코드 묶음)를 넘기는 호출 |

그래서 `implementation`, `compileOnly`, `runtimeOnly`는 **이름이 다른 메서드**다. 블록 안에 블록이 들어갈 수도 있다 (`java { toolchain { ... } }`).

같은 일을 Kotlin으로 쓰는 `build.gradle.kts`도 있다. [ADR-0007](../design/adr/0007-tech-stack.md) 6장에 적힌 선택 이유는 이렇다.

- Maven이 아닌 이유: XML이 길고, 국내 새 프로젝트는 Gradle이 많다.
- Kotlin DSL이 아닌 이유: IDE 자동 완성은 Kotlin이 더 잘 되지만, 국내 예제와 블로그는 Groovy가 더 많다.
- 감수한 것: Groovy는 **실행해 봐야 오타를 안다.** 따옴표 하나, 괄호 하나로 빌드가 깨지고 에러 메시지가 길다. 그래서 `./gradlew dependencies`로 실제로 들어간 라이브러리를 확인하는 습관을 들이기로 했다.

📚 [Groovy DSL 문법 기초](https://docs.gradle.org/current/userguide/groovy_build_script_primer.html)

---

여기부터는 `order-service/build.gradle`을 위에서부터 한 블록씩 읽는다.

## 7. `plugins`: 기능 추가하기

`order-service/build.gradle:1-5`

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '4.2.0'
    id 'io.spring.dependency-management' version '1.1.7'
}
```

Gradle 자체는 Java를 모른다. **플러그인**(Gradle에 기능을 끼워 넣는 확장)을 붙여야 Java 빌드를 할 줄 알게 된다.

| 플러그인 | 추가해 주는 것 | 없으면 |
|---|---|---|
| `java` | `src/main/java` 폴더 규칙, `compileJava`, `test`, `jar` 태스크, `implementation` 같은 의존성 종류 | `.java`를 컴파일할 줄 모른다 |
| `org.springframework.boot` (4.2.0) | `bootJar`(실행 가능한 `.jar` 만들기), `bootRun`(서버 바로 실행) 태스크 | 의존성 `.jar`가 안 들어간 `.jar`만 생겨서 `java -jar`로 실행이 안 된다 |
| `io.spring.dependency-management` (1.1.7) | 의존성 **버전을 생략**할 수 있게 해 준다 | 의존성마다 버전을 직접 적고, 서로 맞는 버전 조합도 직접 찾아야 한다 |

- `id '...'`는 문법 ②(괄호 생략 호출)다. `version '4.2.0'`도 이어서 붙는 호출이다.
- `java` 플러그인은 Gradle에 내장돼 있어서 버전이 없다. 나머지 둘은 밖에서 받아 오므로 버전을 적는다.
- **Spring Boot 버전을 바꾸는 곳이 바로 `org.springframework.boot` 플러그인 버전**이다.
- 세 플러그인의 근거는 [ADR-0007](../design/adr/0007-tech-stack.md)의 의존성 표에 있다 (1장 Java 21, 2장 Spring Boot, 6장 Gradle).

### 버전 생략이 되는 원리

Spring Boot 팀은 "Boot 4.2.0과 잘 맞는 라이브러리 버전 목록"을 만들어 둔다. 이걸 **BOM**(Bill of Materials, 부품 목록)이라고 한다. dependency-management 플러그인이 Boot 플러그인 버전에 맞는 BOM을 읽어서, 버전이 비어 있는 의존성에 채워 넣는다.

실제로 `./gradlew dependencies`로 보면 버전을 안 적었는데 이렇게 채워져 있다.

```
+--- org.springframework.boot:spring-boot-starter-webmvc -> 4.2.0
+--- org.projectlombok:lombok -> 1.18.48
\--- com.mysql:mysql-connector-j -> 26.10.0
```

### 실제로 생기는 `.jar` 두 개

```
build/libs/
├── order-service-0.0.1-SNAPSHOT.jar         ← bootJar: 의존성까지 다 들어 있음. java -jar 로 실행
└── order-service-0.0.1-SNAPSHOT-plain.jar   ← jar: 내 .class 만. 단독 실행 불가
```

📚 [Spring Boot Gradle 플러그인](https://docs.spring.io/spring-boot/gradle-plugin/index.html) (4.x), [의존성 관리](https://docs.spring.io/spring-boot/gradle-plugin/managing-dependencies.html)

## 8. `group`, `version`, `description`

`order-service/build.gradle:7-9`

```groovy
group = 'com.minishop'
version = '0.0.1-SNAPSHOT'
description = 'order-service'
```

라이브러리 세계에서 모든 `.jar`는 **좌표**(group:name:version)로 구분한다. 11장의 `'org.springframework.boot:spring-boot-starter-webmvc'`도 이 좌표다.

| 항목 | 뜻 | 우리 값 |
|---|---|---|
| `group` | 만든 조직. 보통 도메인을 거꾸로 쓴다 (`minishop.com` → `com.minishop`) | `com.minishop` |
| name | 프로젝트 이름. `settings.gradle`의 `rootProject.name` | `order-service` |
| `version` | 버전. `-SNAPSHOT`은 "아직 개발 중, 확정 아님"이라는 관례 | `0.0.1-SNAPSHOT` |
| `description` | 설명. 빌드에는 영향 없음 | `order-service` |

### `com.miniShop` → `com.minishop`으로 바꾼 이유 (PR #5, 커밋 `2ed3ef5`)

```diff
-group = 'com.miniShop'
+group = 'com.minishop'
```

- 기록된 이유: [CLAUDE.md](../../CLAUDE.md) 기술 스택의 "정리할 것"에 "Java 관례상 `com.minishop`으로 맞춘다"고 적혀 있다.
- 그 관례: Java 언어 명세(JLS 6.1)는 패키지 이름을 **소문자**로 쓰라고 권한다. group도 보통 패키지 앞부분과 같게 쓴다.
- 실제 코드의 패키지는 처음부터 `com.minishop.orderservice`(소문자)였다 (`order-service/src/main/java/com/minishop/orderservice/OrderServiceApplication.java`). group만 대문자 S라서 서로 어긋나 있던 걸 맞췄다.
- **이 변경으로 동작이 바뀌는 것은 없다.** `group`은 이 프로젝트를 라이브러리로 배포(publish)할 때 쓰이는 이름이고, 우리는 서버를 배포할 뿐 라이브러리로 내놓지 않는다. 일관성을 맞춘 정리 작업이다.
- 주의: `group`은 Java **패키지**를 정하지 않는다. 패키지는 `.java` 파일 맨 위의 `package com.minishop.orderservice;`와 폴더 구조가 정한다.

📚 [Java 이름 관례 (JLS 6.1)](https://docs.oracle.com/javase/specs/jls/se21/html/jls-6.html#jls-6.1)

## 9. `java { toolchain }`: 어떤 JDK로 컴파일하나

`order-service/build.gradle:11-15` (근거: [ADR-0007](../design/adr/0007-tech-stack.md) 1장 Java 21)

```groovy
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}
```

- **툴체인(toolchain)**: 컴파일과 테스트에 쓸 JDK.
- "Gradle을 실행한 Java가 몇 버전이든, **컴파일과 테스트는 Java 21로** 해라"라는 뜻이다.
- 내 컴퓨터에 설치된 JDK 중에서 21을 찾아 쓴다. 없으면 에러가 난다. (우리 설정에는 JDK를 자동으로 받아 오는 설정이 없다.)
- 없으면 어떻게 되나: Gradle을 실행한 Java로 컴파일한다. 내 PC는 21, 동료 PC는 17이면 `record` 같은 최신 문법이 동료 PC에서 컴파일 에러가 날 수 있다. 툴체인은 Wrapper가 Gradle 버전을 고정하듯 **JDK 버전을 고정**한다.
- `JavaLanguageVersion.of(21)`: `JavaLanguageVersion` 클래스의 `of`라는 **static 메서드**(객체를 만들지 않고 클래스 이름으로 바로 부르는 메서드)에 21을 넘겨 "Java 21"을 나타내는 값을 만든다.

📚 [Java 툴체인](https://docs.gradle.org/current/userguide/toolchains.html)

## 10. `repositories`: 어디서 받아 오나

`order-service/build.gradle:17-19`

```groovy
repositories {
    mavenCentral()
}
```

- 의존성 `.jar`를 **어느 저장소에서** 받을지 정한다. `mavenCentral()`은 Maven Central을 쓰라는 메서드 호출이다.
- 회사에서는 사내 저장소(Nexus 등)를 여기에 추가하기도 한다.
- 없으면: `Cannot resolve external dependency ... because no repositories are defined` 에러로 의존성을 하나도 못 받는다.

## 11. `dependencies`: 무엇을, 언제 쓰나

`order-service/build.gradle:21-40`. 의존성마다 "왜 넣었나"는 [ADR-0007의 "지금 `build.gradle`에 있는 의존성과 근거" 표](../design/adr/0007-tech-stack.md)가 기준이다. 새 의존성은 근거 ADR이 있어야 하고, 이 표는 0번 세션이 관리한다.

### 좌표 읽기

```
'org.springframework.boot : spring-boot-starter-webmvc'   (+ 버전은 BOM이 채움)
       group                       name
```

### 의존성 종류(configuration): "어느 클래스패스에 넣나"

2장에서 클래스패스는 **컴파일용**과 **실행용**이 따로 있다고 했다. 의존성 앞의 단어는 그 `.jar`를 어디에 넣을지 정한다.

| 종류 | 컴파일 클래스패스 | 실행 클래스패스 (= 최종 `.jar`) | 언제 쓰나 |
|---|---|---|---|
| `implementation` | ✅ | ✅ | 대부분. 코드에서 쓰고, 실행할 때도 필요 |
| `compileOnly` | ✅ | ❌ | 컴파일할 때만 필요하고 실행 땐 필요 없음 (Lombok) |
| `runtimeOnly` | ❌ | ✅ | 코드에서 직접 쓰지 않지만 실행 땐 필요 (MySQL 드라이버) |
| `annotationProcessor` | (별도) | ❌ | 컴파일 중에 코드를 **만들어 주는** 프로그램 (Lombok) |

앞에 `test`가 붙으면(`testImplementation` 등) 같은 뜻인데 **테스트 코드(`src/test`)에만** 적용된다. 최종 `.jar`에는 안 들어간다.

실제로 확인한 결과 (`./gradlew dependencies --configuration ...`):

```
compileClasspath (컴파일용)          runtimeClasspath (실행용)
+--- lombok            ← 있음        (lombok 없음)
+--- starter-data-jpa                +--- starter-data-jpa
+--- starter-flyway                  +--- starter-flyway
+--- starter-validation              +--- starter-validation
+--- starter-webmvc                  +--- starter-webmvc
\--- flyway-mysql                    +--- flyway-mysql
     (mysql 드라이버 없음)            \--- mysql-connector-j  ← 있음
```

### Lombok은 왜 두 줄(`compileOnly` + `annotationProcessor`)인가

- Lombok은 `@Getter`를 보고 **컴파일하는 동안** getter 메서드 코드를 만들어 넣는다. 만들어진 `.class`에는 getter가 이미 들어 있어서 실행할 때는 Lombok이 필요 없다 → `compileOnly`.
- `compileOnly`: 내 코드가 `@Getter`라는 **이름을 알게** 해 준다. 없으면 `cannot find symbol`.
- `annotationProcessor`: javac가 컴파일 중에 Lombok을 **실행해서 코드를 만들게** 해 준다. 없으면 `@Getter`는 컴파일되지만 getter가 안 생겨서 `getName()`을 부르는 곳에서 컴파일 에러가 난다.
- 그래서 둘 다 필요하고, 테스트 코드용으로 `testCompileOnly`, `testAnnotationProcessor`도 따로 적는다.

### MySQL 드라이버는 왜 `runtimeOnly`인가

- 이 줄(`build.gradle:28`)은 프로젝트 생성 커밋 `e969ec5`에서 생성 도구가 넣은 그대로다. `runtimeOnly`를 고른 이유를 따로 적은 기록은 없다. MySQL을 쓰는 근거만 [ADR-0007](../design/adr/0007-tech-stack.md) 3장에 있다.
- 일반적으로 드라이버를 `runtimeOnly`로 두는 이유는 이렇다.
  - 우리 코드는 JPA와 JDBC(Java 표준 DB 접속 규격)의 **인터페이스**만 보고 짠다. "MySQL 전용 클래스"를 직접 import하지 않는다.
  - 실제로 MySQL과 통신하는 구현체(드라이버)는 실행할 때만 있으면 된다.
  - 컴파일 클래스패스에 없으니 실수로 MySQL 전용 클래스를 import하면 컴파일 에러가 난다. 코드가 특정 DB에 묶이는 것을 막아 준다.

### 우리 의존성 한 줄씩

| 줄 | 하는 일 |
|---|---|
| `implementation 'org.springframework.boot:spring-boot-starter-webmvc'` | Spring MVC로 REST API를 만든다. 내장 톰캣(웹 서버)과 JSON 변환(Jackson 3)이 같이 온다. Boot 3에서는 `starter-web`이었다 |
| `implementation 'org.springframework.boot:spring-boot-starter-data-jpa'` | JPA(Hibernate)와 Spring Data JPA. DB 테이블을 객체로 다룬다 |
| `implementation 'org.springframework.boot:spring-boot-starter-validation'` | `@NotBlank` 같은 요청 값 검증 (Bean Validation) |
| `implementation 'org.springframework.boot:spring-boot-starter-flyway'` | Flyway: DB 테이블 구조 변경을 SQL 파일로 버전 관리한다 |
| `implementation 'org.flywaydb:flyway-mysql'` | Flyway가 MySQL을 다룰 수 있게 하는 추가 모듈 (DB 종류별로 분리돼 있다) |
| `compileOnly` / `annotationProcessor 'org.projectlombok:lombok'` | Lombok (위 설명) |
| `runtimeOnly 'com.mysql:mysql-connector-j'` | MySQL 드라이버 (위 설명) |
| `testImplementation '...-starter-webmvc-test'` 외 3줄 | Boot 4는 테스트 스타터가 **기능별로** 나뉘었다. 기능 스타터마다 짝이 되는 `-test` 스타터가 있다 (JUnit 5, AssertJ, Mockito 등이 따라온다) |
| `testImplementation 'org.springframework.boot:spring-boot-testcontainers'` | Spring Boot와 Testcontainers 연결 (`@ServiceConnection` 등) |
| `testImplementation 'org.testcontainers:testcontainers-junit-jupiter'` | JUnit 5 테스트에서 Docker 컨테이너를 자동으로 켜고 끄기 (`@Testcontainers`, `@Container`) |
| `testImplementation 'org.testcontainers:testcontainers-mysql'` | 테스트용 MySQL 컨테이너 |
| `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'` | Gradle이 JUnit 5 테스트를 **실행**할 때 쓰는 런처. 테스트 코드에서 직접 쓰지 않으므로 runtimeOnly |

📚 [Java 라이브러리 의존성 종류](https://docs.gradle.org/current/userguide/java_plugin.html#sec:java_plugin_and_dependency_management), [Spring Boot 4.0 마이그레이션 가이드](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide) (스타터 이름 변경)

## 12. `tasks.named('test')`: JUnit 5로 테스트 실행

`order-service/build.gradle:42-44`

```groovy
tasks.named('test') {
    useJUnitPlatform()
}
```

- `tasks.named('test')`: 이미 있는 `test` 태스크(`java` 플러그인이 만든 것)를 이름으로 찾는다. 문법 ②(괄호 있는 호출)다.
- `{ useJUnitPlatform() }`: 그 태스크 설정에 넘기는 블록(문법 ③). 안에서 `useJUnitPlatform()`을 호출한다.
- 뜻: "테스트를 **JUnit Platform(JUnit 5)** 방식으로 찾아서 실행해라".
- 없으면: Gradle은 기본으로 옛 방식(JUnit 4)으로 테스트를 찾기 때문에, `@Test`(JUnit 5)로 쓴 테스트를 **하나도 찾지 못한다.**

📚 [Gradle 테스트](https://docs.gradle.org/current/userguide/java_testing.html)

## 13. 자주 쓰는 명령어

모두 **서버 폴더 안**(`order-service/` 또는 `payment-service/`)에서 실행한다.

| 명령어 | 하는 일 |
|---|---|
| `./gradlew --version` | 쓰이는 Gradle, Java 버전 확인 |
| `./gradlew tasks` | 실행할 수 있는 태스크 목록 |
| `./gradlew compileJava` | 컴파일만 |
| `./gradlew test` | 테스트 실행 (Testcontainers 테스트는 Docker가 켜져 있어야 함) |
| `./gradlew build` | 컴파일 + 테스트 + `.jar` 만들기 전부 |
| `./gradlew bootRun` | 서버 실행 |
| `./gradlew clean` | `build/` 폴더 삭제 (다음 빌드를 처음부터) |
| `./gradlew dependencies --configuration runtimeClasspath` | 실행 클래스패스에 들어가는 의존성 트리 |

## 14. 자주 헷갈리는 점

- **`.jar`인데 Git에 올리나?** → 기준은 "다시 만들 수 있느냐". `build/`는 안 올리고 `gradle-wrapper.jar`는 올린다 (4장).
- **Gradle은 프로젝트 안에 있나?** → 프로젝트 안에는 Wrapper(스크립트와 설정)만 있고, Gradle 본체는 `~/.gradle/wrapper/dists/`에 있다 (4장).
- **ADR-0005와 ADR-0006을 섞지 않기.**

  | | 무엇을 정했나 | 축 |
  |---|---|---|
  | [ADR-0005](../design/adr/0005-service-split.md) | 기능을 **어느 서버에서 실행**하나. 주문·재고를 트랜잭션으로 묶으려고 한 서버에 두고, 결제만 따로 | 아키텍처 (모놀리식 / MSA) |
  | [ADR-0006](../design/adr/0006-monorepo.md) | 코드를 **어디에 보관하고 어떻게 빌드**하나. 레포 하나, 빌드는 서버마다, 공통 모듈 없음 | 레포 / 빌드 구성 |

- **miniShop은 MSA가 아니다.** 주문 서버(모놀리식) + 외부 결제 서버를 흉내 낸 서버다 (ADR-0005).
- **`group`이 패키지를 정하나?** → 아니다. 패키지는 `.java`의 `package` 선언과 폴더가 정한다 (8장).
