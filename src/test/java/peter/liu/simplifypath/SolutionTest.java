package peter.liu.simplifypath;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

public class SolutionTest {

	@Test
	public void test() {
		assertEquals("/home", new Solution().simplifyPath("/home/"));

	}

}
