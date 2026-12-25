package com.quantumtrace.storage.service;

public interface ObjectStorageService {

    StoredObject upload(String bucket, String objectKey, byte[] content, String contentType);

    byte[] download(String bucket, String objectKey);

    boolean exists(String bucket, String objectKey);

    void delete(String bucket, String objectKey);
}
