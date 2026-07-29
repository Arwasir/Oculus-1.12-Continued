package io.github.douira.glsl_transformer.cst.token_filter;

import io.github.douira.glsl_transformer.job_parameter.JobParameters;
import oculus.org.antlr.v4.runtime.Token;

public class ChannelFilter<P extends JobParameters> extends TokenFilter<P> {
    private final TokenChannel channel;

    public ChannelFilter(TokenChannel channel) {
        this.channel = channel;
    }

    @Override
    public boolean isTokenAllowed(Token token) {
        return true;
    }
}
