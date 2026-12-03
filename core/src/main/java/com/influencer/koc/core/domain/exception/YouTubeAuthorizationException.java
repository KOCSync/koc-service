package com.influencer.koc.core.domain.exception;

/** Only fixed application-owned codes/messages may be displayed after an OAuth redirect. */
public class YouTubeAuthorizationException extends IllegalStateException {
    private final String code;
    private final String publicMessage;
    public YouTubeAuthorizationException(String operation, String code, String publicMessage) {
        super("YouTube request failed (" + operation + ")"); this.code=code; this.publicMessage=publicMessage;
    }
    public String code(){return code;}
    public String publicMessage(){return publicMessage;}
}
