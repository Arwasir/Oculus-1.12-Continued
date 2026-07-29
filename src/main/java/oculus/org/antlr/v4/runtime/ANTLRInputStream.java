package oculus.org.antlr.v4.runtime;

import java.io.InputStream;
import java.io.Reader;

public class ANTLRInputStream implements CharStream {
    public ANTLRInputStream(InputStream input) {
    }

    public ANTLRInputStream(Reader input) {
    }

    public ANTLRInputStream(String input) {
    }

    @Override
    public String getText(Interval interval) {
        return "";
    }

    @Override
    public void consume() {
    }

    @Override
    public int LA(int i) {
        return 0;
    }

    @Override
    public int mark() {
        return 0;
    }

    @Override
    public void release(int marker) {
    }

    @Override
    public void rewind(int marker) {
    }

    @Override
    public void rewind() {
    }

    @Override
    public void reset() {
    }

    @Override
    public void seek(int index) {
    }

    @Override
    public int index() {
        return 0;
    }

    @Override
    public int size() {
        return 0;
    }

    @Override
    public String getSourceName() {
        return "";
    }


}
