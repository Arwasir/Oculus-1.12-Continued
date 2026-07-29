package org.anarres.cpp;

public class Preprocessor implements AutoCloseable {
    public Preprocessor() {
    }

    public void setListener(PreprocessorListener listener) {
    }

    public void addInput(Source source) {
    }

    public void addInput(String source) {
    }

    public void addFeature(Feature feature) {
    }

    public void removeFeature(Feature feature) {
    }

    public void addMacro(String name) throws LexerException {
    }

    public void addMacro(String name, String value) throws LexerException {
    }

    public void addMacro(String name, String[] args, String value) throws LexerException {
    }

    public Token token() throws LexerException {
        return null;
    }

    @Override
    public void close() {
    }
}
