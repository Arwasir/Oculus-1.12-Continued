package org.anarres.cpp;

public class DefaultPreprocessorListener implements PreprocessorListener {
    @Override
    public void handleError(Source source, int line, int column, String msg) throws LexerException {
    }

    @Override
    public void handleWarning(Source source, int line, int column, String msg) throws LexerException {
    }
}
