package org.sun.testnexus.grpc;

@FunctionalInterface
public interface TokenProvider {
    String getToken();
}
