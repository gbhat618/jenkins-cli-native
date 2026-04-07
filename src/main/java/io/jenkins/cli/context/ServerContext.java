package io.jenkins.cli.context;

public record ServerContext(String name, String url, String user, String token, String mode) {

    public String maskedToken() {
        if (token == null || token.length() <= 6) {
            return "****";
        }
        return token.substring(0, 3) + "..." + token.substring(token.length() - 3);
    }
}
