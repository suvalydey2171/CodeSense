/** Additional families introduced after freezing the source rules and fitter. */
public class Holdout {
    public static int histogram(int[] input) {
        int[] bins = new int[256];
        for (int i = 0; i < input.length; i++) bins[input[i] & 255]++;
        return bins[0];
    }

    public static int histogramPeak(int[] input) {
        int[] bins = new int[16];
        int peak = 0;
        for (int x : input) {
            int count = ++bins[x & 15];
            if (count > peak) peak = count;
        }
        return peak;
    }

    public static int binaryLocate(int[] ordered) {
        int lo = 0, hi = ordered.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (ordered[mid] < 0) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    public static int binaryUpper(int[] ordered) {
        int lo = -1, hi = ordered.length;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (ordered[mid] > 0) hi = mid;
            else lo = mid;
        }
        return hi;
    }

    public static int rotate(int[] values) {
        int first = values[0];
        for (int i = 1; i < values.length; i++) values[i-1] = values[i];
        values[values.length-1] = first;
        return values[0];
    }

    public static int rotateRight(int[] values) {
        int last = values[values.length-1];
        for (int i = values.length - 1; i > 0; --i) values[i] = values[i-1];
        values[0] = last;
        return last;
    }

    public static int polynomial(int[] coefficients) {
        int sum = 0;
        for (int i = 0; i < coefficients.length; i++) {
            int power = 1;
            for (int k = 0; k < i; k++) power *= 3;
            sum += coefficients[i] * power;
        }
        return sum;
    }

    public static int horner(int[] coefficients) {
        int sum = 0;
        for (int i = coefficients.length; i > 0; i--) sum = 3 * sum + coefficients[i-1];
        return sum;
    }

    public static int endpoints(int[] data) {
        if (data.length == 1) return data[0];
        return data[data.length-1] ^ data[0];
    }

    public static int swapEnds(int[] data) {
        int x = data[0];
        data[0] = data[data.length-1];
        data[data.length-1] = x;
        return data[0];
    }

    public static int selection(int[] values) {
        for (int i = 0; i < values.length; i++) {
            int min = i;
            for (int j = i + 1; j < values.length; j++) if (values[j] < values[min]) min = j;
            int tmp = values[i];
            values[i] = values[min];
            values[min] = tmp;
        }
        return values[0];
    }

    public static int selectionMax(int[] values) {
        for (int end = values.length; end > 0; end--) {
            int max = 0;
            for (int i = 1; i < end; i++) if (values[i] > values[max]) max = i;
            int tmp = values[max];
            values[max] = values[end-1];
            values[end-1] = tmp;
        }
        return values[0];
    }
}
