# CLAUDE.md

## 프로젝트 개요

- Jekyll + **Chirpy 테마** 기반 GitHub Pages 블로그 (`https://S-Onix.github.io`)
- 목적: **기술 및 도메인 학습 정리** — 학습 과정과 기록을 동시에 남긴다
- 언어: 한국어 (`lang: ko-KR`), 시간대: `Asia/Seoul`

## 디렉터리 구조

- `_posts/` — 블로그 글. 파일명: `YYYY-MM-DD-slug.md`
- `assets/img/` — 이미지 (글별 하위 폴더 권장: `assets/img/posts/<slug>/`)
- `_tabs/` — About, Archives, Categories, Tags 페이지
- `_config.yml` — 사이트 설정
- 새 글 생성: `./new-post.ps1 -Title "제목"` (Windows) / `./new-post.sh` (bash)

## 로컬 미리보기

- 최초 1회 / `_javascript` 변경 시: `npm i && npm run build` (→ `assets/js/dist`, git 미추적)
- 실행: `bundle exec jekyll s` → `http://127.0.0.1:4000`
- 글 작성 후 Playwright MCP로 로컬 페이지를 열어 Mermaid 렌더링과 레이아웃을 확인한다
- front matter 값이 `[`, `:`, `#` 등으로 시작하거나 포함하면 반드시 따옴표로 감싼다 (YAML 파싱 오류로 글이 빌드에서 빠짐)

## 글 작성 규칙

### Front matter

```yaml
---
title: 제목
date: YYYY-MM-DD HH:MM:SS +0900
categories: [대분류, 소분류]   # 최대 2단계
tags: [소문자, 태그]
mermaid: true                  # Mermaid 다이어그램 사용 시 필수
---
```

- `date`는 반드시 `+0900` 오프셋을 붙인다
- 시리즈 글은 slug를 `topic-name1`, `topic-name2`처럼 번호로 잇고, 이전/다음 글을 본문에 링크한다
- 기존 카테고리/태그를 먼저 확인하고(`grep -h "^categories\|^tags" _posts/*.md`) 재사용한다. 같은 의미의 새 태그를 만들지 않는다

### 글 구조

기존 글의 형식을 따른다.

```markdown
## 📌 소개
- 소개 : 무엇을, 어떤 방식으로 학습했는지
- 목표 : 이 글을 읽고 나면 알게 되는 것
- 기준 버전 : (예: Java 21, Spring Boot 3.x)

## 📝 본문
### 핵심 개념 → 동작 원리(다이어그램) → 코드 예시 → 주의점/오해

## 🤔 회고
- 새로 알게 된 것 / 헷갈렸던 것 / 더 공부할 것

## 📚 참고 자료
```

- **학습 내용(사실)** 과 **나의 생각/회고(의견)** 를 섹션으로 구분한다
- 핵심 정의는 `>` 인용 블록으로 한 문장 요약한다

## 도식화 규칙

- 핵심 개념마다 **최소 1개 이상의 다이어그램**을 넣는다
- 기본 도구는 **Mermaid** (Chirpy 기본 지원, `mermaid: true` 필요). 상황별 선택:
  - 요청/응답 흐름, 계층 간 호출 → `sequenceDiagram`
  - 처리 순서, 분기 → `flowchart`
  - 클래스/인터페이스 관계, 디자인 패턴 → `classDiagram`
  - 상태 전이 (트랜잭션, 스레드, TCP 상태 등) → `stateDiagram-v2`
  - 테이블 관계 → `erDiagram`
- 단순한 계층/트리 구조는 기존처럼 텍스트 트리(` ``` ` 코드 블록)를 써도 된다
- 다이어그램 하나에 노드는 15개 이하로 유지하고, 복잡하면 나눈다
- 다이어그램 바로 아래에 1~3줄로 "이 그림에서 볼 것"을 설명한다

## 신뢰성 규칙

- **모든 기술적 주장은 1차 출처로 뒷받침한다**: 공식 문서, 스펙(RFC, JLS, JEP, JSR), 공식 소스 코드
  - 라이브러리/프레임워크 문서는 **Context7 MCP**로 해당 버전 문서를 확인한 뒤 작성한다
  - 내부 동작 설명은 가능하면 GitHub 소스 코드 링크(커밋/태그 고정 링크)를 단다
  - 블로그/위키 등 2차 출처만으로 사실을 단정하지 않는다
- **버전을 명시한다** — 버전에 따라 달라지는 동작은 "Spring Boot 3.2 기준"처럼 범위를 밝힌다
- 확인하지 못한 내용은 단정하지 말고 `> ⚠️ 확인 필요:` 로 표시한다
- 코드 예시는 실제로 컴파일/실행 가능한 형태로 작성한다 (생략 시 `// ...` 표시)
- 출처는 글 하단 `## 📚 참고 자료`에 `[제목](URL)` 형식으로 모은다

## 작업 시 주의

- 테마 파일(`_layouts`, `_includes`, `_sass`, `_javascript`)은 요청 없이 수정하지 않는다
- 기존 글을 수정할 때는 내용(학습 기록)은 보존하고, 오류 수정/보강 위주로 한다
- 커밋은 요청할 때만 한다
