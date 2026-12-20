package interview.learn_from_heart;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.TimeUnit;

/**
 * 写法 E：Flow + SubmissionPublisher——带需求信号的异步发布订阅。
 * 
 * FlowObserverDemo
 */
public class FlowObserverDemo {
    public static void main(String[] args) throws InterruptedException {
		ExecutorService executor = Executors.newFixedThreadPool(2);
		CountDownLatch done = new CountDownLatch(1);
		try {
			try (SubmissionPublisher<String> publisher = new SubmissionPublisher<>(executor, 8)) {
				publisher.subscribe(new Flow.Subscriber<String>() {
					private Flow.Subscription subscription;

					@Override
					public void onSubscribe(Flow.Subscription value) {
						subscription = value;
						subscription.request(1);
					}

					@Override
					public void onNext(String item) {
						System.out.println(item);
						subscription.request(1);
					}

					@Override
					public void onError(Throwable error) {
						System.err.println(error);
						done.countDown();
					}

					@Override
					public void onComplete() {
						done.countDown();
					}
				});
				publisher.submit("order-paid");
			}
            
			if (!done.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("subscriber did not finish");
			}
		} finally {
			executor.shutdown();
			if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
				executor.shutdownNow();
			}
		}
	}

}
