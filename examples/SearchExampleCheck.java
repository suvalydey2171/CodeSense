/** Compare SearchExample.search with a full linear scan. Run from the repository root. */
public class SearchExampleCheck {
    public static void main(String[] args) {
        int[] data = {10, 20, 30, 40, 50, 60, 70, 80};
        int failures = 0;
        for (int target = 10; target <= 90; target += 10) {
            int expected = -1;
            for (int i = 0; i < data.length; i++) {
                if (data[i] == target) {
                    expected = i;
                    break;
                }
            }
            int actual = SearchExample.search(data.clone(), target);
            System.out.printf("%s  target=%d  expected=%d  actual=%d%n",
                    actual == expected ? "PASS" : "FAIL", target, expected, actual);
            if (actual != expected) failures++;
        }
        if (SearchExample.search(new int[0], 7) != -1) throw new AssertionError("Empty array");
        if (SearchExample.search(new int[]{7, 7}, 7) != 0) throw new AssertionError("First duplicate");
        if (failures > 0) throw new AssertionError(failures + " failed searches");
        System.out.println("All 11 searches passed.");
    }
}
