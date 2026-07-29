package oculus.org.antlr.v4.runtime;

public interface IntStream {
    void consume();

    int LA(int i);

    int mark();

    void release(int marker);

    void rewind(int marker);

    void rewind();

    void reset();

    void seek(int index);

    int index();

    int size();

    String getSourceName();
}
