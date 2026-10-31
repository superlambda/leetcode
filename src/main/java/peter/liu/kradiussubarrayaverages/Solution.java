package peter.liu.kradiussubarrayaverages;

public class Solution {
public int[] getAverages(int[] nums, int k) {
        int[] averages = new int[nums.length];
        boolean accumulated = false;
        long subTotal = 0;
        for (int i = 0; i < nums.length; i++) {
            if(i - k < 0 || i + k >= nums.length ) {
                averages[i] = -1;
            } else {
                if (!accumulated) {
                    for (int j = i - k; j <= i + k; j++) {
                        subTotal += nums[j];
                    }
                    accumulated = true;
                } else {
                    subTotal = subTotal - nums[i - k - 1] + nums[i+k];
                }
                averages[i] = (int) (subTotal / (2 * k + 1));
            }
        }
        return averages;
    }
}
