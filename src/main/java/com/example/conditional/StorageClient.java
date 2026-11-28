package com.example.conditional;

/**
 * Sample storage contract used to demonstrate @Primary, @Qualifier, Map injection, and factory @Bean selection.
 */
public interface StorageClient {

    String type();

    class LocalStorageClient implements StorageClient {
        @Override
        public String type() {
            return "local";
        }
    }

    class S3StorageClient implements StorageClient {
        @Override
        public String type() {
            return "s3";
        }
    }
}
