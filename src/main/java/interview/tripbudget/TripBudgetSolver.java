package interview.tripbudget;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TripBudgetSolver {

    public List<Integer> findWaysToSpend(int numDaysInEachCity, int totalBudget,
        Map<String, List<Integer>> pricesPerCity) {
            List<String> cities = new ArrayList<>(pricesPerCity.keySet());
            List<Integer> result = new ArrayList<>();
            boolean[] used = new boolean[cities.size()];
            backtrack(cities, pricesPerCity, used, 0, numDaysInEachCity, 0, totalBudget, result);
            return result;
    }

    private void backtrack(List<String> cities, Map<String, List<Integer>> pricesPerCity, boolean[] used, 
        int position, int k, int currentCost, int totalBudget, List<Integer> result) {
            if (currentCost > totalBudget) {
                return;
            }
            if (position == cities.size()) {
                result.add(currentCost);
                return;
            }
            for (int i = 0; i< cities.size(); i++) {
                if (used[i]) continue;
                List<Integer> prices = pricesPerCity.get(cities.get(i));
                int blockCost = sumRange(prices, position * k, position * k + k);
                used[i] = true;
                backtrack(cities, pricesPerCity, used, position + 1, k, currentCost + blockCost, totalBudget, result);
                used[i] = false;
            }

    }
    private int sumRange(List<Integer> prices, int from, int to) {
        int sum = 0;
        for(int i = from; i <to; i++) {
            sum += prices.get(i);
        }
        return sum;
    }



}
