package interview.tripbudget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TripBudgetSolverTest {

	private final TripBudgetSolver solver = new TripBudgetSolver();

	@Test
	void singleCitySingleBlockWithinBudgetReturnsItsCost() {
		Map<String, List<Integer>> prices = Map.of("A", List.of(5, 6));

		assertEquals(List.of(11), solver.findWaysToSpend(2, 11, prices));
	}

	@Test
	void singleCityOverBudgetReturnsNoWays() {
		Map<String, List<Integer>> prices = Map.of("A", List.of(5, 6));

		assertTrue(solver.findWaysToSpend(2, 10, prices).isEmpty());
	}

	@Test
	void blockCostDependsOnTheCityPositionInTheTrip() {
		// 每个城市占连续 2 天：位置 0 -> 第 0、1 天，位置 1 -> 第 2、3 天
		Map<String, List<Integer>> prices = new LinkedHashMap<>();
		prices.put("A", List.of(1, 2, 3, 4));
		prices.put("B", List.of(10, 20, 30, 40));

		// A 先 B 后：(1 + 2) + (30 + 40) = 73
		// B 先 A 后：(10 + 20) + (3 + 4) = 37
		assertEquals(List.of(37, 73), sortedCosts(solver.findWaysToSpend(2, 100, prices)));
	}

	@Test
	void budgetPrunesOrderingsWhoseRunningCostExceedsIt() {
		Map<String, List<Integer>> prices = tripPrices();

		// 只有 B 先 A 后（37）在预算内；A 先 B 后（73）超出预算
		assertEquals(List.of(37), solver.findWaysToSpend(2, 50, prices));

		// 预算 2 时两个城市的第一段（3 和 30）就已经超支，没有任何走法
		assertTrue(solver.findWaysToSpend(2, 2, prices).isEmpty());
	}

	@Test
	void budgetBoundaryIsInclusive() {
		Map<String, List<Integer>> prices = tripPrices();

		assertEquals(List.of(37), solver.findWaysToSpend(2, 37, prices));
		assertTrue(solver.findWaysToSpend(2, 36, prices).isEmpty());
	}

	@Test
	void enumeratesEveryCityPermutation() {
		// 3 个城市、每个 1 天：3! = 6 种排列，每种总价都是 1 + 2 + 3 = 6
		Map<String, List<Integer>> prices = Map.of(
			"A", List.of(1, 1, 1),
			"B", List.of(2, 2, 2),
			"C", List.of(3, 3, 3));

		assertEquals(List.of(6, 6, 6, 6, 6, 6), sortedCosts(solver.findWaysToSpend(1, 6, prices)));
	}

	@Test
	void emptyCityListYieldsSingleZeroCostWay() {
		assertEquals(List.of(0), solver.findWaysToSpend(3, 100, Map.of()));
	}

	private static Map<String, List<Integer>> tripPrices() {
		Map<String, List<Integer>> prices = new LinkedHashMap<>();
		prices.put("A", List.of(1, 2, 3, 4));
		prices.put("B", List.of(10, 20, 30, 40));
		return prices;
	}

	// 返回的代价顺序取决于 Map 的遍历顺序，比较前先排序
	private static List<Integer> sortedCosts(List<Integer> costs) {
		List<Integer> sorted = new ArrayList<>(costs);
		sorted.sort(null);
		return sorted;
	}
}
