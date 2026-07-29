package org.anarres.cpp;

public class Token {
    public static final int EOF = 0;

    private int type;
    private String text;

    public Token() {
    }

    public Token(int type, String text) {
        this.type = type;
        this.text = text;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public int getLine() {
        return 0;
    }

    public int getColumn() {
        return 0;
    }
}
