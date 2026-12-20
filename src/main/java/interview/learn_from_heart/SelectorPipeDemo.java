package interview.learn_from_heart;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Pipe;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;

/**
 * 写法 D：Selector + 非阻塞 Pipe——用最小就绪循环理解多路复用。
 * 
 * SelectorPipeDemo
 */
public class SelectorPipeDemo {
    public static void main(String[] args) throws Exception {
        Pipe pipe = Pipe.open();
        try (Pipe.SourceChannel source = pipe.source();
                Pipe.SinkChannel sink = pipe.sink();
                Selector selector = Selector.open()) {
            source.configureBlocking(false);
            source.register(selector, SelectionKey.OP_READ);
            ByteBuffer message = ByteBuffer.wrap("ping".getBytes(StandardCharsets.UTF_8));
            while (message.hasRemaining()) {
                sink.write(message);
            }
            ByteBuffer received = ByteBuffer.allocate(4);
            long start = System.nanoTime();
            while (received.hasRemaining()) {
                if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5)) {
                    throw new IOException("read timeout");
                }
                selector.select(100);
                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();
                    if (key.isReadable() && source.read(received) < 0) {
                        throw new EOFException("incomplete message");
                    }
                }
            }
            received.flip();
            System.out.println(StandardCharsets.UTF_8.decode(received)); // ping
        }
    }
}
