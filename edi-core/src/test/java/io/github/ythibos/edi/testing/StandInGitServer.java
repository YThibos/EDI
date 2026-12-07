package io.github.ythibos.edi.testing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public final class StandInGitServer implements AutoCloseable {

    private static final String BASIC = "Basic ";
    private static final int UNAUTHORISED = 401;
    private static final int FORBIDDEN = 403;
    private static final int NOT_FOUND = 404;
    private static final int OK = 200;
    private static final byte[] HEADER_END = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);

    private final HttpServer server;
    private final Path repository;
    private final String path;
    private final Optional<String> token;
    private final List<String> presentedTokens = new CopyOnWriteArrayList<>();

    private StandInGitServer(Path repository, String path, Optional<String> token) throws IOException {
        this.repository = repository;
        this.path = path;
        this.token = token;
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::answered);
        this.server.start();
    }

    public static boolean canServe() {
        try {
            Process execPath = new ProcessBuilder("git", "--exec-path").redirectErrorStream(true).start();
            String directory = new String(execPath.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            return execPath.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS) && Files.isExecutable(Path.of(directory, "git-http-backend"));
        } catch (IOException missing) {
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while asking git where its programs live.", interrupted);
        }
    }

    public static StandInGitServer serving(Path repository, String path) throws IOException {
        return new StandInGitServer(repository, path, Optional.empty());
    }

    public static StandInGitServer servingOnlyTo(String token, Path repository, String path) throws IOException {
        return new StandInGitServer(repository, path, Optional.of(token));
    }

    public String host() {
        return "localhost";
    }

    public String origin() {
        return "http://" + host() + ":" + server.getAddress().getPort();
    }

    public String url() {
        return origin() + "/" + path + ".git";
    }

    public List<String> presentedTokens() {
        return List.copyOf(presentedTokens);
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void answered(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (admitted(exchange)) {
                servedByGit(exchange);
            }
        }
    }

    private boolean admitted(HttpExchange exchange) throws IOException {
        if (token.isEmpty()) {
            return true;
        }
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith(BASIC)) {
            exchange.getResponseHeaders().add("WWW-Authenticate", "Basic realm=\"stand-in forge\"");
            exchange.sendResponseHeaders(UNAUTHORISED, -1);
            return false;
        }
        String presented = passwordIn(authorization);
        presentedTokens.add(presented);
        if (!presented.equals(token.get())) {
            exchange.sendResponseHeaders(FORBIDDEN, -1);
            return false;
        }
        return true;
    }

    private static String passwordIn(String authorization) {
        String credentials = new String(Base64.getDecoder().decode(authorization.substring(BASIC.length())), StandardCharsets.UTF_8);
        return credentials.substring(credentials.indexOf(':') + 1);
    }

    private void servedByGit(HttpExchange exchange) throws IOException {
        String requested = exchange.getRequestURI().getRawPath();
        String served = "/" + path + ".git";
        if (!requested.startsWith(served + "/")) {
            exchange.sendResponseHeaders(NOT_FOUND, -1);
            return;
        }
        byte[] body = exchange.getRequestBody().readAllBytes();
        byte[] output = cgiOutput(exchange, "/" + repository.getFileName() + requested.substring(served.length()), body);
        answeredWith(exchange, output);
    }

    private byte[] cgiOutput(HttpExchange exchange, String pathInfo, byte[] body) throws IOException {
        ProcessBuilder backend = new ProcessBuilder("git", "http-backend").redirectError(ProcessBuilder.Redirect.DISCARD);
        Map<String, String> environment = backend.environment();
        environment.put("GIT_PROJECT_ROOT", repository.getParent().toString());
        environment.put("GIT_HTTP_EXPORT_ALL", "1");
        environment.put("PATH_INFO", pathInfo);
        environment.put("REQUEST_METHOD", exchange.getRequestMethod());
        environment.put("QUERY_STRING", Optional.ofNullable(exchange.getRequestURI().getRawQuery()).orElse(""));
        environment.put("CONTENT_TYPE", Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Type")).orElse(""));
        environment.put("CONTENT_LENGTH", String.valueOf(body.length));
        environment.put("REMOTE_USER", "stand-in");
        environment.put("REMOTE_ADDR", "127.0.0.1");
        Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Encoding")).ifPresent(encoding -> environment.put("HTTP_CONTENT_ENCODING", encoding));
        Process process = backend.start();
        try (OutputStream input = process.getOutputStream()) {
            input.write(body);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        process.getInputStream().transferTo(output);
        awaitExit(process);
        return output.toByteArray();
    }

    private static void awaitExit(Process process) throws IOException {
        try {
            if (!process.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("git http-backend did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds.");
            }
        } catch (InterruptedException interrupted) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Waiting for git http-backend was interrupted.", interrupted);
        }
    }

    private static void answeredWith(HttpExchange exchange, byte[] output) throws IOException {
        int end = indexOf(output, HEADER_END);
        int status = OK;
        for (String header : new String(output, 0, end, StandardCharsets.ISO_8859_1).split("\r\n")) {
            int colon = header.indexOf(':');
            String name = header.substring(0, colon).strip();
            String value = header.substring(colon + 1).strip();
            if (name.equalsIgnoreCase("Status")) {
                status = Integer.parseInt(value.split(" ")[0]);
            } else {
                exchange.getResponseHeaders().add(name, value);
            }
        }
        byte[] body = Arrays.copyOfRange(output, end + HEADER_END.length, output.length);
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            exchange.getResponseBody().write(body);
        }
    }

    private static int indexOf(byte[] output, byte[] mark) {
        for (int start = 0; start + mark.length <= output.length; start++) {
            if (Arrays.equals(output, start, start + mark.length, mark, 0, mark.length)) {
                return start;
            }
        }
        throw new IllegalStateException("git http-backend answered without its headers: " + new String(output, StandardCharsets.UTF_8));
    }
}
