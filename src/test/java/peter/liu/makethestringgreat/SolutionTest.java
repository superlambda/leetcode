package peter.liu.makethestringgreat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class SolutionTest {

	@Test
	public void testMakeGood() {
		assertEquals("leetcode", new Solution().makeGood("leEeetcode"));
	}
}
