package io.github.douira.glsl_transformer.cst.token_filter;

import io.github.douira.glsl_transformer.job_parameter.JobParameters;
import oculus.org.antlr.v4.runtime.Token;

public class TokenFilter<P extends JobParameters> {
    public boolean isTokenAllowed(Token token) {
        return true;
    }
}
