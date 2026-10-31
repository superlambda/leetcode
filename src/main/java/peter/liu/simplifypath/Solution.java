package peter.liu.simplifypath;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedList;
import java.util.Stack;

/**
 * Given an absolute path for a file (Unix-style), simplify it.
 * 
 * For example, path = "/home/", => "/home" path = "/a/./b/../../c/", => "/c"
 * 
 * @author superlambda
 *
 */
public class Solution {

	public String simplifyPath(String path) {
		String[] splited = path.split("/");
        Deque<String> stack = new ArrayDeque<> ();
        for (String s: splited) {
            if (s.isEmpty() || ".".equals(s)) {
                continue;
            } 
            
            if ("..".equals(s)) {
                stack.pollLast();
            } else {
                stack.offerLast(s);
            }
        }
        
        StringBuilder result = new StringBuilder();
        for (String s: stack) {
            result.append("/").append(s);
        }
        if (result.isEmpty()) {
            result.append("/");
        }
        return result.toString();
	}
}
