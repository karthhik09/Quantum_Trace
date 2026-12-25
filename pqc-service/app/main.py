import base64
import os
from typing import Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from app.crypto import (
    ALGORITHM_ML_DSA_65,
    KeyStore,
    generate_keypair,
    sign_message,
    verify_signature,
)

app = FastAPI(
    title="QuantumTrace PQC Service",
    version="1.0.0",
    description="Isolated ML-DSA-65 (NIST FIPS 204) research prototype service using liboqs.",
)

key_store = KeyStore(os.getenv("PQC_KEY_STORE_DIR", "/data/keys"))


class GenerateKeyRequest(BaseModel):
    keyId: str = Field(..., min_length=1, max_length=128)
    organisationId: str = Field(..., min_length=1, max_length=64)
    algorithm: str = Field(default=ALGORITHM_ML_DSA_65)


class KeyInfoResponse(BaseModel):
    keyId: str
    organisationId: str
    algorithm: str
    publicKeyBase64: str
    publicKeyHash: str
    publicKeyBytes: int
    status: str
    createdAt: str
    revokedAt: Optional[str] = None


class SignRequest(BaseModel):
    keyId: str
    algorithm: str = Field(default=ALGORITHM_ML_DSA_65)
    domainSeparator: str
    canonicalPayload: str


class SignResponse(BaseModel):
    keyId: str
    algorithm: str
    signatureBase64: str
    schemaVersion: int = 1


class VerifyRequest(BaseModel):
    keyId: str
    algorithm: str = Field(default=ALGORITHM_ML_DSA_65)
    domainSeparator: str
    canonicalPayload: str
    signatureBase64: str


class VerifyResponse(BaseModel):
    valid: bool
    keyId: str
    algorithm: str
    status: str


def _domain_message(domain_separator: str, canonical_payload: str) -> bytes:
    return f"{domain_separator}\n{canonical_payload}".encode("utf-8")


@app.get("/health")
def health():
    return {"status": "UP", "algorithm": ALGORITHM_ML_DSA_65}


@app.post("/api/keys/generate", response_model=KeyInfoResponse, status_code=201)
def generate_key(request: GenerateKeyRequest):
    if request.algorithm != ALGORITHM_ML_DSA_65:
        raise HTTPException(status_code=400, detail=f"Unsupported algorithm: {request.algorithm}")
    if key_store.exists(request.keyId):
        raise HTTPException(status_code=409, detail=f"Key already exists: {request.keyId}")

    try:
        public_key, private_key = generate_keypair(request.algorithm)
        metadata = key_store.save_key(
            request.keyId,
            request.organisationId,
            request.algorithm,
            public_key,
            private_key,
        )
        # Private key stays inside KeyStore and is never returned.
        return KeyInfoResponse(**metadata)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.get("/api/keys/{key_id}", response_model=KeyInfoResponse)
def get_key(key_id: str):
    try:
        return KeyInfoResponse(**key_store.get_metadata(key_id))
    except KeyError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc


@app.post("/api/keys/{key_id}/revoke", response_model=KeyInfoResponse)
def revoke_key(key_id: str):
    try:
        return KeyInfoResponse(**key_store.revoke_key(key_id))
    except KeyError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc


@app.post("/api/sign", response_model=SignResponse)
def sign(request: SignRequest):
    try:
        metadata = key_store.get_metadata(request.keyId)
    except KeyError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc

    if metadata["status"] == "REVOKED":
        raise HTTPException(status_code=409, detail=f"Key is revoked and cannot sign new events: {request.keyId}")
    if request.algorithm != metadata["algorithm"]:
        raise HTTPException(status_code=400, detail="Algorithm does not match registered key")

    try:
        private_key = key_store.get_private_key(request.keyId)
        message = _domain_message(request.domainSeparator, request.canonicalPayload)
        signature = sign_message(metadata["algorithm"], private_key, message)
        return SignResponse(
            keyId=request.keyId,
            algorithm=metadata["algorithm"],
            signatureBase64=base64.b64encode(signature).decode("ascii"),
            schemaVersion=1,
        )
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc


@app.post("/api/verify", response_model=VerifyResponse)
def verify(request: VerifyRequest):
    try:
        metadata = key_store.get_metadata(request.keyId)
    except KeyError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc

    if request.algorithm != metadata["algorithm"]:
        return VerifyResponse(valid=False, keyId=request.keyId, algorithm=request.algorithm, status="ALGORITHM_MISMATCH")

    try:
        public_key = base64.b64decode(metadata["publicKeyBase64"])
        signature = base64.b64decode(request.signatureBase64)
        message = _domain_message(request.domainSeparator, request.canonicalPayload)
        valid = verify_signature(metadata["algorithm"], public_key, message, signature)

        if not valid:
            status = "INVALID_SIGNATURE"
        elif metadata["status"] == "REVOKED":
            # Historical signatures may still be inspected against a retained revoked key.
            status = "VALID_HISTORICAL_REVOKED_KEY"
        else:
            status = "VALID"

        return VerifyResponse(valid=valid, keyId=request.keyId, algorithm=metadata["algorithm"], status=status)
    except Exception:
        return VerifyResponse(valid=False, keyId=request.keyId, algorithm=metadata["algorithm"], status="INVALID_INPUT")

