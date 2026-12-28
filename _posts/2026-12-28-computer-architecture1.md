---
title: "컴퓨터 구조 1편 - 메모리 계층과 캐시"
date: 2026-12-28 22:27:56 +0900
categories: [CS, 컴퓨터구조]
tags: [자바, JVM, 컴퓨터구조, 캐시]
mermaid: true
published: false
---

## 📌 소개

- 소개 : 자바 개발자의 눈으로 메모리 계층과 CPU 캐시를 정리하고, 직접 측정해 확인합니다.
- 목표 : 캐시가 데이터를 찾는 과정을 계산할 수 있고, 같은 O(n)이라도 속도가 다른 이유를 설명할 수 있습니다.
- 기준 버전 : JDK 21 (HotSpot), x86-64

## 📝 본문

## 1. 왜 메모리 계층이 필요한가

> 메모리 계층(memory hierarchy)은 작고 빠른 저장소를 크고 느린 저장소 앞에 두어, 평균적으로 빠르고 큰 메모리처럼 보이게 하는 구조입니다.

CPU가 DRAM에서 값을 하나 가져오려면 수백 사이클이 걸립니다. 매번 DRAM까지 가면 CPU는 대부분의 시간을 기다리며 보냅니다. 그렇다고 전부 빠른 메모리로 만들기에는 너무 비쌉니다.

그래서 자주 쓸 데이터만 작고 빠른 메모리에 복사해 둡니다. 이것이 **캐시(cache)**입니다.

## 2. 전체 구조와 지연 시간

```mermaid
flowchart TD
    subgraph CORE["CPU 코어 (코어마다 있음)"]
        R["레지스터"] --> L1["L1 데이터 캐시"]
        L1 --> L2["L2 캐시"]
    end
    L2 --> L3["L3 캐시 (여러 코어가 공유)"]
    L3 --> D["DRAM (자바 힙이 있는 곳)"]
    D --> S["SSD (파일, DB 데이터)"]
```

**이 그림에서 볼 것**: 아래로 갈수록 크고 느립니다. 자바 힙은 DRAM에 있고, 최근에 쓴 일부만 캐시에 복사되어 있습니다.

흔한 구성을 그린 것이며 CPU마다 다릅니다. L2를 여러 코어가 공유하는 설계도 있고, L3가 코어 묶음마다 따로 있기도 합니다. 6장에서 측정한 CPU가 L3가 나뉜 경우입니다.

아래는 **Intel Core i7-6700(Skylake, 4.0GHz) 한 모델의 실측값**입니다. CPU마다 값이 다르므로 비율에 주목합니다.

| 계층 | 크기 | 지연 시간 | 환산 | L1을 1초로 치면 |
|---|---|---|---|---|
| L1 데이터 | 32KB, 8-way | 4 사이클 | 1ns | 1초 |
| L2 | 256KB, 4-way | 12 사이클 | 3ns | 3초 |
| L3 | 8MB, 16-way | 42 사이클 | 약 10.5ns | 약 10초 |
| DRAM | - | 42 사이클 + 51ns | 약 62ns | 약 1분 |

## 3. 캐시가 통하는 이유: 지역성과 캐시 라인

> 지역성(locality)은 프로그램이 최근에 쓴 데이터와 그 주변 데이터를 곧 다시 쓰는 경향입니다.

| 종류 | 의미 | 자바 예시 |
|---|---|---|
| 시간 지역성(temporal) | 방금 쓴 값을 곧 다시 쓴다 | 반복문의 `sum` 변수 |
| 공간 지역성(spatial) | 방금 쓴 값의 이웃을 곧 쓴다 | `arr[i]` 다음 `arr[i+1]` |

캐시는 값 하나가 아니라 **캐시 라인(cache line)** 단위로 데이터를 옮깁니다. 이 글에서 다루는 CPU는 64바이트입니다. `int`는 4바이트이므로 하나를 읽으면 최대 16개가 함께 올라옵니다.

```text
arr[0]을 읽음 (배열 데이터가 라인 경계에서 시작한다고 가정)

|<----------- 캐시 라인 64바이트 ----------->|
| [0]  | [1]  | [2]  |  ...  | [14] | [15] |
  미스   히트   히트            히트   히트
```

프리페처가 없다고 가정하면, 순차 접근은 16번 중 1번만 미스입니다. 미스율은 1/16, 즉 6.25%입니다.

## 4. 캐시는 데이터를 어떻게 찾는가

> 주소를 tag, index, offset으로 나눕니다. index로 자리를 고르고, tag로 찾던 데이터가 맞는지 확인하고, offset으로 라인 안의 위치를 찾습니다.

`HashMap`과 비슷합니다. index는 버킷 번호, tag는 키 비교에 해당합니다. 단, `HashMap`은 버킷에 계속 담을 수 있지만 **캐시는 칸 수가 고정이라 꽉 차면 기존 라인을 내보냅니다.**

### 주소 분해 계산

L1 데이터 캐시가 32KB, 8-way, 64바이트 라인일 때입니다.

1. 전체 라인 수 = 32,768 / 64 = 512개
2. 세트(set) 수 = 512 / 8 = 64개
3. offset = log2(64) = 6비트
4. index = log2(64) = 6비트
5. tag = 나머지 상위 비트

```text
주소 0x12345678의 하위 12비트 = 0x678 = 0110 0111 1000

|    tag    | index (6비트) | offset (6비트) |
|  0x12345  |    011001     |     111000     |
              = 세트 25번     = 56번째 바이트
```

### 조회 과정

```mermaid
flowchart TD
    A["1. 주소를 tag, index, offset으로 분해"] --> B["2. index로 세트 선택"]
    B --> C{"3. 세트 안에 tag가 같은 유효한 라인이 있는가?"}
    C -->|"예 (hit)"| D["4. offset 위치의 값을 CPU에 전달"]
    C -->|"아니오 (miss)"| E["5. 다음 계층에서 라인을 가져옴"]
    E --> F{"6. 세트에 빈칸이 있는가?"}
    F -->|"예"| H["8. 라인 저장"]
    F -->|"아니오"| G["7. 교체 정책으로 한 라인을 내보냄"]
    G --> H
    H --> D
```

**이 그림에서 볼 것**: 캐시 전체가 아니라 **세트 하나만** 검사합니다(2, 3). 미스가 나면 값 하나가 아니라 라인 전체를 가져옵니다(5).

### 라인을 어디에 둘 수 있는가

| 방식 | 들어갈 수 있는 곳 | 특징 |
|---|---|---|
| 직접 사상(direct-mapped) | 정확히 1칸 | 단순하지만 충돌이 잦다 |
| N-way 집합 연관(set-associative) | 세트 안의 N칸 중 하나 | 둘의 절충 |
| 완전 연관(fully associative) | 아무 칸이나 | 충돌은 없지만 검사 비용이 크다 |

내보낼 라인을 고르는 기본 개념은 가장 오래 쓰지 않은 것을 버리는 LRU(Least Recently Used)입니다. 실제 CPU는 근사 방식을 쓰기도 합니다. 예를 들어 Skylake의 L1은 Tree-PLRU로 측정되었습니다.

## 5. 미스와 쓰기

### 미스의 세 종류

| 종류 | 원인 | 줄이는 방법 |
|---|---|---|
| Compulsory(cold) | 그 라인에 처음 접근함 | 공간 지역성 활용, 프리페치 |
| Capacity | 작업 데이터가 캐시보다 큼 | 데이터 축소, 나눠서 처리 |
| Conflict | 여러 라인이 같은 세트에 몰림 | 접근 간격이나 배치 변경 |

**하드웨어 프리페처(prefetcher)**는 접근 패턴을 보고 다음 라인을 미리 가져옵니다. 배열 순차 순회에는 잘 맞지만, 무작위 접근은 예측하기 어렵습니다.

### 미스율이 조금만 달라도 차이가 크다

평균 접근 시간 = 히트 시간 + 미스율 × 미스 페널티

L2와 L3를 무시하고 미스가 나면 곧바로 DRAM(246사이클)에 간다고 단순화합니다.

- 히트율 99% : 4 + 0.01 × 246 = 약 6.5사이클
- 히트율 97% : 4 + 0.03 × 246 = 약 11.4사이클

히트율은 2%p 차이인데 평균 시간은 약 1.8배입니다.

### 쓰기 정책

| 상황 | 선택지 | 동작 |
|---|---|---|
| 히트 | write-through | 아래 계층에도 바로 쓴다 |
| 히트 | write-back | 캐시에만 쓰고, 내보낼 때 아래에 쓴다 |
| 미스 | write-allocate | 라인을 가져온 뒤 쓴다 |
| 미스 | no-write-allocate | 캐시에 올리지 않고 아래에 바로 쓴다 |

```mermaid
stateDiagram-v2
    state "캐시에 없음" as Empty
    state "Clean (아래 계층과 같음)" as Clean
    state "Dirty (캐시만 최신)" as Dirty
    Empty --> Clean: 읽기 미스, 라인 적재
    Empty --> Dirty: 쓰기 미스, 적재 후 쓰기
    Clean --> Dirty: 쓰기
    Dirty --> Dirty: 추가 쓰기
    Clean --> Empty: 교체, 그냥 버림
    Dirty --> Empty: 교체, 아래 계층에 기록
```

**이 그림에서 볼 것**: write-back과 write-allocate를 함께 쓰는, 코어 하나일 때의 단순화한 모습입니다. Dirty 라인만 내보낼 때 기록 비용이 듭니다.

## 6. 직접 측정해 보기

측정 환경은 다음과 같습니다.

- CPU : AMD Ryzen AI 9 365. 코어당 L1 데이터 48KB, L2 1MB. **L3는 16MB(논리 CPU 0~7)와 8MB(논리 CPU 8~19)로 나뉘어 있습니다.** Windows API(`GetLogicalProcessorInformationEx`)로 확인했습니다.
- 실행 환경 : Windows 11, Microsoft OpenJDK 21.0.11, `-Xms4g -Xmx4g`
- 방법 : 프로세스를 한쪽 코어 묶음에 고정하고, 워밍업 후 여러 번 잰 중앙값을 구했습니다. 묶음마다 두 번 실행해 나온 범위를 적었습니다.
- 전체 코드 : [CacheLab.java](/assets/code/posts/computer-architecture1/CacheLab.java)

> ⚠️ JMH가 아닌 간단한 측정입니다. 절대값보다 경향을 봐야 합니다.

### 실험 1. 데이터가 커지면 접근 시간은 어떻게 변하는가

방금 읽은 값이 다음에 읽을 위치를 알려 주는 배열을 무작위 순서로 따라갑니다. 다음 위치를 미리 알 수 없어 접근 시간이 그대로 드러납니다.

```java
static long chase(int[] next, int steps) {
    int p = 0;
    for (int i = 0; i < steps; i++) p = next[p];
    return p;
}
```

| 데이터 크기 | L3 16MB 쪽 코어 | L3 8MB 쪽 코어 |
|---|---|---|
| 16KB | 1.0~1.1ns | 1.7ns |
| 32KB | 1.0~1.1ns | 1.6~1.7ns |
| 256KB | 3.1~3.2ns | 4.9~5.1ns |
| 512KB | 3.0~3.2ns | 4.9~5.1ns |
| 2MB | 8.4~8.7ns | 13~15ns |
| 4MB | 10~11ns | 18~23ns |
| **8MB** | **12~18ns** | **86~90ns** |
| 12MB | 69~97ns | 112~113ns |
| 32MB | 116~123ns | 130~155ns |
| 64MB | 122~136ns | 134~160ns |
| 256MB | 137~145ns | 151~179ns |

- **계단이 보입니다.** 32KB까지는 L1(48KB), 512KB까지는 L2(1MB)에 들어가 시간이 평평합니다. 그다음은 L3, 마지막은 DRAM입니다.
- **같은 8MB인데 어느 코어에서 실행했는지에 따라 약 5~7배 차이가 납니다.** 한쪽은 16MB L3에 여유 있게 들어가지만, 다른 쪽은 8MB L3를 꽉 채워 밀려나기 때문으로 볼 수 있습니다. 작은 데이터에서도 약 1.6배 차이가 나므로 코어 속도의 차이도 일부 섞여 있습니다.
- **용량에 다 차기 전부터 느려집니다.** 12MB는 16MB L3보다 작은데도 크게 느려졌습니다. 캐시는 다른 스레드나 운영체제와 함께 쓰고, 충돌 미스도 생깁니다.
- 64MB 이상에서는 주소 변환 캐시(TLB)의 미스도 섞여 있습니다.

코어를 고정하지 않은 첫 측정에서는 8MB가 142~182ns로 나왔습니다. L3 합계 24MB만 보면 설명되지 않는 값이었고, 코어를 고정해 다시 재면서 L3가 나뉜 영향을 확인했습니다.

### 실험 2. 2차원 배열은 어느 방향으로 돌아야 하는가

자바의 `int[][]`는 하나의 큰 사각형이 아니라 **배열을 가리키는 참조의 배열**입니다. 한 행의 데이터는 HotSpot에서 연속이지만, 행끼리 붙어 있다는 보장은 없습니다.

```java
// 행 우선: 같은 라인의 이웃을 이어서 읽는다
for (int r = 0; r < n; r++)
    for (int c = 0; c < n; c++) sum += a[r][c];

// 열 우선: 매번 다른 행, 즉 다른 라인으로 건너뛴다
for (int c = 0; c < n; c++)
    for (int r = 0; r < n; r++) sum += a[r][c];
```

실험 2와 3은 L3 16MB 쪽 코어의 결과입니다.

| `int[4096][4096]` 합계 | 시간 |
|---|---|
| 행 우선 | 1.3~1.5ms |
| 열 우선 | 25~68ms (**약 19~46배**) |

둘 다 O(n²)이고 덧셈 횟수도 같습니다. 다른 것은 메모리 접근 순서입니다. 다만 이 차이가 전부 캐시 미스 때문은 아닙니다. 행 우선은 프리페처와 SIMD의 도움을 받기 쉽고, 열 우선은 한 행이 약 16KB라 접근할 때마다 다른 4KB 페이지로 넘어가 TLB 부담도 큽니다.

### 실험 3. 배열과 컬렉션은 얼마나 다른가

```mermaid
flowchart LR
    subgraph P["int[]"]
        P1["값 | 값 | 값 (연속)"]
    end
    subgraph W["Integer[] / ArrayList"]
        W1["참조 | 참조 (연속)"] --> O1["Integer"]
        W1 --> O2["Integer"]
    end
    subgraph L["LinkedList"]
        N1["Node"] -->|"next"| N2["Node"]
        N1 -->|"item"| I1["Integer"]
        N2 -->|"item"| I2["Integer"]
    end
```

**이 그림에서 볼 것**: 화살표 하나가 메모리 접근 한 번이고, 캐시 미스가 날 수 있는 지점입니다. 그림에서 `prev` 참조는 생략했습니다.

정수 500만 개를 더한 결과입니다.

| 구조 | 시간 | 원소당 메모리 |
|---|---|---|
| `int[]` | 0.4~0.5ms | 4바이트 |
| `ArrayList<Integer>` | 3.1~3.5ms | 20바이트 |
| `Integer[]` (생성 순서) | 2.9~3.9ms | 20바이트 |
| `Integer[]` (순서를 섞음) | 21~25ms | 20바이트 |
| `LinkedList<Integer>` | 16~19ms | 40바이트 |

원소당 메모리는 압축 참조를 켠 64비트 HotSpot에서 계산한 값입니다(`Integer` 16바이트, `Node` 24바이트, 참조 4바이트). 배열 헤더와 여유 공간은 뺐습니다.

- **같은 `Integer[]`인데 순서만 섞어도 약 6~7배 느려졌습니다.** 원소 수도 연산도 같고, 객체를 찾아가는 순서만 다릅니다.
- **`LinkedList`는 현재 노드를 읽어야 다음 노드의 주소를 압니다.** 이런 접근을 포인터 추적(pointer chasing)이라고 하며, 미스가 나면 다음 단계도 함께 기다립니다. 이 실험은 노드를 순서대로 한꺼번에 만들었으므로, 노드가 힙 곳곳에 흩어지면 더 느려질 수 있습니다.

> ⚠️ 객체의 실제 배치는 할당 순서, GC, JVM 구현에 따라 달라집니다. JVM 명세는 객체의 내부 구조를 정하지 않습니다.

## 7. 시스템 디자인과의 연결

Redis 같은 애플리케이션 캐시도 "느린 저장소 앞에 작고 빠른 복사본을 둔다"는 원리는 같습니다.

| | CPU 캐시 | 애플리케이션 캐시 (Redis) |
|---|---|---|
| 관리 주체 | 하드웨어가 자동으로 | 개발자가 키, TTL, 무효화를 설계 |
| 단위 | 고정 크기 라인 | 크기가 제각각인 키-값 |
| 교체 | 세트 안에서 LRU 근사 등 | 근사 LRU, LFU, TTL 기반 등에서 선택 |
| 원본과의 불일치 | 하드웨어가 코어 간 일관성을 관리 | cache-aside는 일관성을 보장하지 않음 |

"한 번 갈 때 많이 가져온다"는 원리도 통합니다. CPU는 라인 단위로 가져오고, Redis에서는 `MGET`이나 파이프라이닝으로 왕복 횟수를 줄입니다.

## 8. 흔한 오해

1. **"Big-O가 같으면 속도도 같다."** Big-O는 연산 횟수의 증가율입니다. 메모리 접근 한 번의 비용은 크게 달라질 수 있습니다.
2. **"캐시에 빈 공간이 있으면 미스가 안 난다."** 같은 세트에 몰리면 충돌 미스가 납니다.
3. **"캐시 크기와 지연 시간은 x86-64의 규격이다."** 명령어 집합이 아니라 각 CPU 구현에 따른 값입니다.
4. **"그러니 항상 `int[]`를 써야 한다."** 먼저 측정해서 병목인지 확인합니다. 데이터가 크고 반복이 많은 경로에서 효과가 있습니다.

## 🎯 확인 질문

### Q1. L1이 48KB, 12-way, 64바이트 라인이면 세트는 몇 개이고 index는 몇 비트인가?

> 49,152 / 64 / 12 = 64세트이고, index는 6비트입니다.

### Q2. `long[]`을 순차로 읽을 때, 프리페처가 없다면 미스율은?

> 라인 하나에 8개가 들어가므로 1/8, 즉 12.5%입니다.

### Q3. ArrayList와 LinkedList의 순회는 둘 다 O(n)인데 왜 속도가 다를 수 있는가?

> LinkedList는 노드를 읽어야 다음 주소를 알기 때문에 미스 대기가 이어지고, 원소당 메모리도 더 큽니다.

## 🤔 회고

- 더 공부할 것 : 코어마다 캐시가 따로 있다면, 한 코어가 바꾼 값을 다른 코어는 어떻게 알게 될까? 다음 편에서 캐시 일관성(MESI), false sharing, `volatile`을 다룹니다.

## 📚 참고 자료

- [7-cpu: Intel Skylake](https://www.7-cpu.com/cpu/Skylake.html)
- [uops.info: Cache Analysis](https://uops.info/cache.html)
- [Cornell CS3410: Caches](https://www.cs.cornell.edu/courses/cs3410/2026sp/notes/caches.html)
- [Ulrich Drepper: What every programmer should know about memory, CPU caches (2007)](https://lwn.net/Articles/252125/)
- [JLS 21, Chapter 10. Arrays](https://docs.oracle.com/javase/specs/jls/se21/html/jls-10.html)
- [JVMS 21, §2.7 Representation of Objects](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-2.html)
- [OpenJDK jdk-21-ga: LinkedList.java](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/LinkedList.java)
- [OpenJDK jdk-21-ga: oop.hpp](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/hotspot/share/oops/oop.hpp)
- [Java 21: HotSpot VM Performance Enhancements](https://docs.oracle.com/en/java/javase/21/vm/java-hotspot-virtual-machine-performance-enhancements.html)
- [Microsoft Learn: GetLogicalProcessorInformationEx](https://learn.microsoft.com/en-us/windows/win32/api/sysinfoapi/nf-sysinfoapi-getlogicalprocessorinformationex)
- [Redis: Key eviction](https://redis.io/docs/latest/develop/reference/eviction/)
- [Azure Architecture Center: Cache-Aside pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/cache-aside)
