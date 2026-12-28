import java.util.*;
import java.util.function.LongSupplier;

public class CacheLab {
    static long sink; // 결과를 사용해 JIT가 계산을 제거하지 못하게 한다

    /** 워밍업 후 여러 번 측정해 중앙값(ns)을 반환한다. */
    static double median(int warmup, int runs, LongSupplier task) {
        for (int i = 0; i < warmup; i++) sink += task.getAsLong();
        double[] t = new double[runs];
        for (int i = 0; i < runs; i++) {
            long s = System.nanoTime();
            sink += task.getAsLong();
            t[i] = System.nanoTime() - s;
        }
        Arrays.sort(t);
        return t[runs / 2];
    }

    static long rowMajor(int[][] a) {
        long sum = 0;
        for (int r = 0; r < a.length; r++)
            for (int c = 0; c < a[r].length; c++) sum += a[r][c];
        return sum;
    }

    static long colMajor(int[][] a) {
        long sum = 0;
        for (int c = 0; c < a[0].length; c++)
            for (int r = 0; r < a.length; r++) sum += a[r][c];
        return sum;
    }

    static long sumPrimitive(int[] a) { long s = 0; for (int v : a) s += v; return s; }
    static long sumBoxed(Integer[] a) { long s = 0; for (Integer v : a) s += v; return s; }
    static long sumList(List<Integer> a) { long s = 0; for (Integer v : a) s += v; return s; }

    /** 다음에 읽을 위치를 방금 읽은 값에서 얻으므로, 접근 시간이 그대로 누적된다. */
    static long chase(int[] next, int steps) {
        int p = 0;
        for (int i = 0; i < steps; i++) p = next[p];
        return p;
    }

    /** 캐시 라인(64바이트 = int 16개)마다 한 칸씩, 모든 라인을 한 번씩 도는 무작위 순환 경로. */
    static int[] randomCycle(int bytes, Random rnd) {
        int lines = bytes / 64;
        int[] order = new int[lines];
        for (int i = 0; i < lines; i++) order[i] = i;
        for (int i = lines - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1), t = order[i]; order[i] = order[j]; order[j] = t;
        }
        int[] next = new int[lines * 16];
        for (int i = 0; i < lines; i++) next[order[i] * 16] = order[(i + 1) % lines] * 16;
        // 시작점 0은 모든 라인을 지나는 순환에 포함된다
        return next;
    }

    public static void main(String[] args) {
        Random rnd = new Random(42);

        System.out.println("[1] 데이터 크기별 무작위 접근 시간");
        int steps = 2_000_000;
        for (int kb : new int[]{16, 32, 256, 512, 2048, 4096, 8192, 12288, 32768, 65536, 262144}) {
            int[] next = randomCycle(kb * 1024, rnd);
            System.out.printf("%7d KB : %6.2f ns/접근%n", kb, median(3, 5, () -> chase(next, steps)) / steps);
        }

        System.out.println("[2] int[4096][4096] 순회");
        int[][] m = new int[4096][4096];
        for (int[] row : m) for (int i = 0; i < row.length; i++) row[i] = rnd.nextInt(100);
        double row = median(10, 11, () -> rowMajor(m)), col = median(10, 11, () -> colMajor(m));
        System.out.printf("행 우선 %.1f ms, 열 우선 %.1f ms, %.1f배%n", row / 1e6, col / 1e6, col / row);

        System.out.println("[3] 정수 500만 개 합계");
        int n = 5_000_000;
        int[] prim = new int[n];
        Integer[] boxed = new Integer[n];
        for (int i = 0; i < n; i++) { prim[i] = rnd.nextInt(1000, 1_000_000); boxed[i] = prim[i]; }
        List<Integer> arrayList = new ArrayList<>(Arrays.asList(boxed));
        List<Integer> linkedList = new LinkedList<>(arrayList);
        Integer[] shuffled = boxed.clone();
        Collections.shuffle(Arrays.asList(shuffled), rnd);
        System.gc();
        System.out.printf("int[]               %6.1f ms%n", median(10, 11, () -> sumPrimitive(prim)) / 1e6);
        System.out.printf("Integer[] 생성 순서 %6.1f ms%n", median(10, 11, () -> sumBoxed(boxed)) / 1e6);
        System.out.printf("Integer[] 섞은 순서 %6.1f ms%n", median(10, 11, () -> sumBoxed(shuffled)) / 1e6);
        System.out.printf("ArrayList           %6.1f ms%n", median(10, 11, () -> sumList(arrayList)) / 1e6);
        System.out.printf("LinkedList          %6.1f ms%n", median(10, 11, () -> sumList(linkedList)) / 1e6);
        if (sink == 42) System.out.println(sink);
    }
}
