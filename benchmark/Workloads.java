import java.util.*;

public class Workloads {

    public static int point2(int[] a) {
        return a[a.length / 2];
    }

    public static int point3(int[] a) {
        return a[a.length / 3];
    }

    public static int point4(int[] a) {
        return a[a.length / 4];
    }

    public static int point5(int[] a) {
        return a[a.length / 5];
    }

    public static int constantLoop2(int[] a) {
        int s = 0;
        for (int i = 0; i < 2; i++) s += a[i];
        return s;
    }

    public static int constantLoop3(int[] a) {
        int s = 0;
        for (int i = 0; i < 3; i++) s += a[i];
        return s;
    }

    public static int constantLoop4(int[] a) {
        int s = 0;
        for (int i = 0; i < 4; i++) s += a[i];
        return s;
    }

    public static int constantLoop5(int[] a) {
        int s = 0;
        for (int i = 0; i < 5; i++) s += a[i];
        return s;
    }

    public static int scan2(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i += 2) s += a[i];
        return s;
    }

    public static int scan3(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i += 3) s += a[i];
        return s;
    }

    public static int scan4(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i += 4) s += a[i];
        return s;
    }

    public static int scan5(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i += 5) s += a[i];
        return s;
    }

    public static int reverse2(int[] a) {
        int s = 0;
        for (int i = a.length; i > 0; i -= 2) s ^= a[i - 1];
        return s;
    }

    public static int reverse3(int[] a) {
        int s = 0;
        for (int i = a.length; i > 0; i -= 3) s ^= a[i - 1];
        return s;
    }

    public static int reverse4(int[] a) {
        int s = 0;
        for (int i = a.length; i > 0; i -= 4) s ^= a[i - 1];
        return s;
    }

    public static int reverse5(int[] a) {
        int s = 0;
        for (int i = a.length; i > 0; i -= 5) s ^= a[i - 1];
        return s;
    }

    public static int search2(int[] a) {
        for (int i = 0; i < a.length; i++) if (a[i] == 2)
            return i;
        return -1;
    }

    public static int search3(int[] a) {
        for (int i = 0; i < a.length; i++) if (a[i] == 3)
            return i;
        return -1;
    }

    public static int search4(int[] a) {
        for (int i = 0; i < a.length; i++) if (a[i] == 4)
            return i;
        return -1;
    }

    public static int search5(int[] a) {
        for (int i = 0; i < a.length; i++) if (a[i] == 5)
            return i;
        return -1;
    }

    public static int jump2(int[] a) {
        int s = 0;
        for (int i = 1; i < a.length; i *= 2) s ^= a[i];
        return s;
    }

    public static int jump3(int[] a) {
        int s = 0;
        for (int i = 1; i < a.length; i *= 3) s ^= a[i];
        return s;
    }

    public static int jump4(int[] a) {
        int s = 0;
        for (int i = 1; i < a.length; i *= 4) s ^= a[i];
        return s;
    }

    public static int jump5(int[] a) {
        int s = 0;
        for (int i = 1; i < a.length; i *= 5) s ^= a[i];
        return s;
    }

    public static int pairs2(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < a.length; j += 2) s += a[i] ^ a[j];
        return s;
    }

    public static int pairs3(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < a.length; j += 3) s += a[i] ^ a[j];
        return s;
    }

    public static int pairs4(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < a.length; j += 4) s += a[i] ^ a[j];
        return s;
    }

    public static int pairs5(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < a.length; j += 5) s += a[i] ^ a[j];
        return s;
    }

    public static int triangle2(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) if (a[j] > a[i] + 2)
            s++;
        return s;
    }

    public static int triangle3(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) if (a[j] > a[i] + 3)
            s++;
        return s;
    }

    public static int triangle4(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) if (a[j] > a[i] + 4)
            s++;
        return s;
    }

    public static int triangle5(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) if (a[j] > a[i] + 5)
            s++;
        return s;
    }

    public static int mixed2(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 1; j < a.length; j *= 2) s += a[j] & a[i];
        return s;
    }

    public static int mixed3(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 1; j < a.length; j *= 3) s += a[j] & a[i];
        return s;
    }

    public static int mixed4(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 1; j < a.length; j *= 4) s += a[j] & a[i];
        return s;
    }

    public static int mixed5(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 1; j < a.length; j *= 5) s += a[j] & a[i];
        return s;
    }

    public static int triples2(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) for (int k = 0; k < j; k++) if (a[i] + a[j] + a[k] < 2)
            s++;
        return s;
    }

    public static int triples3(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) for (int k = 0; k < j; k++) if (a[i] + a[j] + a[k] < 3)
            s++;
        return s;
    }

    public static int triples4(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) for (int k = 0; k < j; k++) if (a[i] + a[j] + a[k] < 4)
            s++;
        return s;
    }

    public static int triples5(int[] a) {
        int s = 0;
        for (int i = 0; i < a.length; i++) for (int j = 0; j < i; j++) for (int k = 0; k < j; k++) if (a[i] + a[j] + a[k] < 5)
            s++;
        return s;
    }

    public static int membership2(ArrayList<Integer> a) {
        int s = 0;
        for (int i = 0; i < a.size(); i++) if (a.contains(i + 2))
            s++;
        return s;
    }

    public static int membership3(ArrayList<Integer> a) {
        int s = 0;
        for (int i = 0; i < a.size(); i++) if (a.contains(i + 3))
            s++;
        return s;
    }

    public static int membership4(ArrayList<Integer> a) {
        int s = 0;
        for (int i = 0; i < a.size(); i++) if (a.contains(i + 4))
            s++;
        return s;
    }

    public static int membership5(ArrayList<Integer> a) {
        int s = 0;
        for (int i = 0; i < a.size(); i++) if (a.contains(i + 5))
            s++;
        return s;
    }

    public static int sort2(ArrayList<Integer> a) {
        Collections.sort(a);
        return a.get(2);
    }

    public static int sort3(ArrayList<Integer> a) {
        Collections.sort(a);
        return a.get(3);
    }

    public static int sort4(ArrayList<Integer> a) {
        Collections.sort(a);
        return a.get(4);
    }

    public static int sort5(ArrayList<Integer> a) {
        Collections.sort(a);
        return a.get(5);
    }

    public static int halve2(int a) {
        if (a <= 1)
            return 2;
        return 2 + halve2(a / 2);
    }

    public static int halve3(int a) {
        if (a <= 1)
            return 3;
        return 3 + halve3(a / 2);
    }

    public static int halve4(int a) {
        if (a <= 1)
            return 4;
        return 4 + halve4(a / 2);
    }

    public static int halve5(int a) {
        if (a <= 1)
            return 5;
        return 5 + halve5(a / 2);
    }

    public static int split2(int a) {
        if (a <= 1)
            return 2;
        return split2(a / 2) ^ split2(a / 2);
    }

    public static int split3(int a) {
        if (a <= 1)
            return 3;
        return split3(a / 2) ^ split3(a / 2);
    }

    public static int split4(int a) {
        if (a <= 1)
            return 4;
        return split4(a / 2) ^ split4(a / 2);
    }

    public static int split5(int a) {
        if (a <= 1)
            return 5;
        return split5(a / 2) ^ split5(a / 2);
    }

    public static int mergeWork2(int a) {
        if (a <= 1)
            return 1;
        int s = 0;
        for (int i = 0; i < a; i++) s += i % 2;
        return s + mergeWork2(a / 2) + mergeWork2(a / 2);
    }

    public static int mergeWork3(int a) {
        if (a <= 1)
            return 1;
        int s = 0;
        for (int i = 0; i < a; i++) s += i % 3;
        return s + mergeWork3(a / 2) + mergeWork3(a / 2);
    }

    public static int mergeWork4(int a) {
        if (a <= 1)
            return 1;
        int s = 0;
        for (int i = 0; i < a; i++) s += i % 4;
        return s + mergeWork4(a / 2) + mergeWork4(a / 2);
    }

    public static int mergeWork5(int a) {
        if (a <= 1)
            return 1;
        int s = 0;
        for (int i = 0; i < a; i++) s += i % 5;
        return s + mergeWork5(a / 2) + mergeWork5(a / 2);
    }

    public static int window2(int[] a) {
        int l = 0;
        for (int r = 0; r < a.length; r++) {
            while (l < r && a[l] > a[r] + 2) l++;
        }
        return l;
    }

    public static int window3(int[] a) {
        int l = 0;
        for (int r = 0; r < a.length; r++) {
            while (l < r && a[l] > a[r] + 3) l++;
        }
        return l;
    }

    public static int window4(int[] a) {
        int l = 0;
        for (int r = 0; r < a.length; r++) {
            while (l < r && a[l] > a[r] + 4) l++;
        }
        return l;
    }

    public static int window5(int[] a) {
        int l = 0;
        for (int r = 0; r < a.length; r++) {
            while (l < r && a[l] > a[r] + 5) l++;
        }
        return l;
    }

    public static int converge2(int[] a) {
        int l = 0;
        int r = a.length - 1;
        while (l < r) {
            if (a[l] < a[r] + 2)
                l++;
            else
                r--;
        }
        return l;
    }

    public static int converge3(int[] a) {
        int l = 0;
        int r = a.length - 1;
        while (l < r) {
            if (a[l] < a[r] + 3)
                l++;
            else
                r--;
        }
        return l;
    }

    public static int converge4(int[] a) {
        int l = 0;
        int r = a.length - 1;
        while (l < r) {
            if (a[l] < a[r] + 4)
                l++;
            else
                r--;
        }
        return l;
    }

    public static int converge5(int[] a) {
        int l = 0;
        int r = a.length - 1;
        while (l < r) {
            if (a[l] < a[r] + 5)
                l++;
            else
                r--;
        }
        return l;
    }

    public static int stack2(int[] a) {
        Deque<Integer> d2 = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!d2.isEmpty() && d2.peek() > a[i]) d2.pop();
            d2.push(a[i]);
        }
        return d2.size();
    }

    public static int stack3(int[] a) {
        Deque<Integer> d3 = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!d3.isEmpty() && d3.peek() > a[i]) d3.pop();
            d3.push(a[i]);
        }
        return d3.size();
    }

    public static int stack4(int[] a) {
        Deque<Integer> d4 = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!d4.isEmpty() && d4.peek() > a[i]) d4.pop();
            d4.push(a[i]);
        }
        return d4.size();
    }

    public static int stack5(int[] a) {
        Deque<Integer> d5 = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!d5.isEmpty() && d5.peek() > a[i]) d5.pop();
            d5.push(a[i]);
        }
        return d5.size();
    }

    public static int whileScan2(int[] a) {
        int i = 0, s = 0;
        while (i < a.length) {
            s += a[i];
            i += 2;
        }
        return s;
    }

    public static int whileScan3(int[] a) {
        int i = 0, s = 0;
        while (i < a.length) {
            s += a[i];
            i += 3;
        }
        return s;
    }

    public static int whileScan4(int[] a) {
        int i = 0, s = 0;
        while (i < a.length) {
            s += a[i];
            i += 4;
        }
        return s;
    }

    public static int whileScan5(int[] a) {
        int i = 0, s = 0;
        while (i < a.length) {
            s += a[i];
            i += 5;
        }
        return s;
    }

    public static int dynamic2(int[] a) {
        int[] dp = new int[a.length];
        for (int i = 1; i < a.length; i++) dp[i] = Math.max(dp[i - 1], a[i] + 2);
        return dp[a.length - 1];
    }

    public static int dynamic3(int[] a) {
        int[] dp = new int[a.length];
        for (int i = 1; i < a.length; i++) dp[i] = Math.max(dp[i - 1], a[i] + 3);
        return dp[a.length - 1];
    }

    public static int dynamic4(int[] a) {
        int[] dp = new int[a.length];
        for (int i = 1; i < a.length; i++) dp[i] = Math.max(dp[i - 1], a[i] + 4);
        return dp[a.length - 1];
    }

    public static int dynamic5(int[] a) {
        int[] dp = new int[a.length];
        for (int i = 1; i < a.length; i++) dp[i] = Math.max(dp[i - 1], a[i] + 5);
        return dp[a.length - 1];
    }
}
