package org.anarres.cpp;

public interface PreprocessorListener {
    void handleError(Source source, int line, int column, String msg) throws LexerException;

    void handleWarning(Source source, int line, int column, String msg) throws LexerException;
}
