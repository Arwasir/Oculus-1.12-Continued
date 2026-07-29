package oculus.org.antlr.v4.runtime;

public interface CharStream extends IntStream {
    String getText(Interval interval);

    interface Interval {
        static Interval of(int a, int b) {
            return null;
        }
    }
}
