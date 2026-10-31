package peter.liu.kradiussubarrayaverages;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

public class SolutionTest {

	@Test
	public void testLargestNumber() {
		// 10 万个元素的字面量会超过 JVM 单方法 64KB 字节码上限，改为生成
		int[] nums = new int[100_000];
		Arrays.fill(nums, 100_000);
		int[] averages = new Solution().getAverages(nums, 40_000);
		for (int i = 0; i < nums.length; i++) {
			int expected = i >= 40_000 && i <= 59_999 ? 100_000 : -1;
			assertEquals(expected, averages[i], "index " + i);
		}
	}

}
