package interview.learn_from_heart;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;

public class WeakReferenceDemo {
    public static void main(String[] args) {
        ReferenceQueue<byte[]> queue = new ReferenceQueue<>();
        byte[] payload = new byte[1024];
        WeakReference<byte[]> reference = new WeakReference<byte[]>(payload, queue);
        System.out.println(reference.get() != null);
        Reference.reachabilityFence(payload);
        payload = null;
        System.gc(); // 请求，不是“现在必须完成回收”的契约
        System.out.println("cleared=" + (reference.get()==null));
        System.out.println("enqueued=" + (queue.poll() != null));
    }

}
