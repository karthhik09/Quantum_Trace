import base64
import hashlib
import json
import os
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, Any

ALGORITHM_ML_DSA_65 = "ML-DSA-65"


def _require_oqs():
    try:
        import oqs  # type: ignore
        return oqs
    except Exception as exc:
        raise RuntimeError(
            "liboqs-python is not available. Run this service via the pqc-service Docker image."
        ) from exc


class KeyStore:
    """Stores ML-DSA-65 key metadata and isolated private key files inside the service volume."""

    def __init__(self, base_dir: str):
        self.base_dir = Path(base_dir)
        self.base_dir.mkdir(parents=True, exist_ok=True)
        self.meta_dir = self.base_dir / "metadata"
        self.priv_dir = self.base_dir / "private"
        self.meta_dir.mkdir(exist_ok=True)
        self.priv_dir.mkdir(exist_ok=True)

    def _meta_path(self, key_id: str) -> Path:
        return self.meta_dir / f"{key_id}.json"

    def _priv_path(self, key_id: str) -> Path:
        return self.priv_dir / f"{key_id}.key"

    def exists(self, key_id: str) -> bool:
        return self._meta_path(key_id).exists()

    def save_key(self, key_id: str, organisation_id: str, algorithm: str, public_key: bytes, private_key: bytes) -> Dict[str, Any]:
        if self.exists(key_id):
            raise FileExistsError(f"Key already exists: {key_id}")

        pub_hash = hashlib.sha256(public_key).hexdigest()
        metadata = {
            "keyId": key_id,
            "organisationId": organisation_id,
            "algorithm": algorithm,
            "publicKeyBase64": base64.b64encode(public_key).decode("ascii"),
            "publicKeyHash": pub_hash,
            "publicKeyBytes": len(public_key),
            "status": "ACTIVE",
            "createdAt": datetime.now(timezone.utc).isoformat(),
            "revokedAt": None,
        }

        priv_path = self._priv_path(key_id)
        priv_path.write_bytes(private_key)
        os.chmod(priv_path, 0o600)

        self._meta_path(key_id).write_text(json.dumps(metadata, indent=2), encoding="utf-8")
        return metadata

    def get_metadata(self, key_id: str) -> Dict[str, Any]:
        path = self._meta_path(key_id)
        if not path.exists():
            raise KeyError(f"Key not found: {key_id}")
        return json.loads(path.read_text(encoding="utf-8"))

    def get_private_key(self, key_id: str) -> bytes:
        path = self._priv_path(key_id)
        if not path.exists():
            raise KeyError(f"Private key not found: {key_id}")
        return path.read_bytes()

    def revoke_key(self, key_id: str) -> Dict[str, Any]:
        metadata = self.get_metadata(key_id)
        if metadata["status"] != "REVOKED":
            metadata["status"] = "REVOKED"
            metadata["revokedAt"] = datetime.now(timezone.utc).isoformat()
            self._meta_path(key_id).write_text(json.dumps(metadata, indent=2), encoding="utf-8")
        return metadata


def generate_keypair(algorithm: str = ALGORITHM_ML_DSA_65) -> tuple[bytes, bytes]:
    if algorithm != ALGORITHM_ML_DSA_65:
        raise ValueError(f"Unsupported algorithm: {algorithm}")
    oqs = _require_oqs()
    with oqs.Signature(algorithm) as signer:
        public_key = signer.generate_keypair()
        private_key = signer.export_secret_key()
        return public_key, private_key


def sign_message(algorithm: str, private_key: bytes, message: bytes) -> bytes:
    if algorithm != ALGORITHM_ML_DSA_65:
        raise ValueError(f"Unsupported algorithm: {algorithm}")
    oqs = _require_oqs()
    with oqs.Signature(algorithm, secret_key=private_key) as signer:
        return signer.sign(message)


def verify_signature(algorithm: str, public_key: bytes, message: bytes, signature: bytes) -> bool:
    if algorithm != ALGORITHM_ML_DSA_65:
        raise ValueError(f"Unsupported algorithm: {algorithm}")
    oqs = _require_oqs()
    with oqs.Signature(algorithm) as verifier:
        return bool(verifier.verify(message, signature, public_key))

