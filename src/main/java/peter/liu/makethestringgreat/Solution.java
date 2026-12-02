package peter.liu.makethestringgreat;

public class Solution {
    public String makeGood(String s) {
        StringBuilder result = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (result.isEmpty()) {
                result.append(c);
            } else {
                if (Character.isUpperCase(c) && result.charAt(result.length() - 1) - c == 32) {
                    result.deleteCharAt(result.length() - 1);
                } else {
                    result.append(c);
                }
            }
        }
        return result.toString();
    }
}