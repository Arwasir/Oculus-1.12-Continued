package oculus.org.antlr.v4.runtime;

public interface Token {
    int EOF = -1;

    int getType();

    String getText();

    int getLine();

    int getCharPositionInLine();

    int getChannel();

    int getStartIndex();

    int getStopIndex();

    oculus.org.antlr.v4.runtime.TokenStream getTokenSource();
}
