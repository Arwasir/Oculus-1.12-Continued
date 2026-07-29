package oculus.org.antlr.v4.runtime;

public interface TokenStream {
    Token LT(int i);

    Token get(int i);

    TokenSource getTokenSource();

    void consume();

    int index();

    void seek(int index);

    int size();

    String getSourceName();
}
