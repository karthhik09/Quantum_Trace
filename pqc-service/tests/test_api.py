import base64
import tempfile
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from app import main as pqc_main
from app.crypto import KeyStore


class PqcApiTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        pqc_main.key_store = KeyStore(self.tmp.name)
        self.client = TestClient(pqc_main.app)

    def tearDown(self):
        self.tmp.cleanup()

    @patch("app.main.verify_signature")
    @patch("app.main.sign_message")
    @patch("app.main.generate_keypair")
    def test_key_lifecycle_sign_verify_and_revoke(self, mock_gen, mock_sign, mock_verify):
        mock_gen.return_value = (b"pub" * 10, b"priv" * 10)
        mock_sign.return_value = b"sig-bytes"
        mock_verify.side_effect = [True, False, True]

        gen_res = self.client.post(
            "/api/keys/generate",
            json={"keyId": "ORG-1-KEY-1", "organisationId": "ORG-1", "algorithm": "ML-DSA-65"},
        )
        self.assertEqual(gen_res.status_code, 201)
        body = gen_res.json()
        self.assertEqual(body["algorithm"], "ML-DSA-65")
        self.assertNotIn("privateKey", body)

        sign_res = self.client.post(
            "/api/sign",
            json={
                "keyId": "ORG-1-KEY-1",
                "algorithm": "ML-DSA-65",
                "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
                "canonicalPayload": "{\"eventId\":\"EVT-1\"}",
            },
        )
        self.assertEqual(sign_res.status_code, 200)
        sig_b64 = sign_res.json()["signatureBase64"]
        self.assertEqual(base64.b64decode(sig_b64), b"sig-bytes")

        valid_res = self.client.post(
            "/api/verify",
            json={
                "keyId": "ORG-1-KEY-1",
                "algorithm": "ML-DSA-65",
                "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
                "canonicalPayload": "{\"eventId\":\"EVT-1\"}",
                "signatureBase64": sig_b64,
            },
        )
        self.assertTrue(valid_res.json()["valid"])
        self.assertEqual(valid_res.json()["status"], "VALID")

        tampered_res = self.client.post(
            "/api/verify",
            json={
                "keyId": "ORG-1-KEY-1",
                "algorithm": "ML-DSA-65",
                "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
                "canonicalPayload": "{\"eventId\":\"EVT-TAMPERED\"}",
                "signatureBase64": sig_b64,
            },
        )
        self.assertFalse(tampered_res.json()["valid"])
        self.assertEqual(tampered_res.json()["status"], "INVALID_SIGNATURE")

        revoke_res = self.client.post("/api/keys/ORG-1-KEY-1/revoke")
        self.assertEqual(revoke_res.status_code, 200)
        self.assertEqual(revoke_res.json()["status"], "REVOKED")

        # Revoked key cannot sign new events.
        blocked_sign = self.client.post(
            "/api/sign",
            json={
                "keyId": "ORG-1-KEY-1",
                "algorithm": "ML-DSA-65",
                "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
                "canonicalPayload": "{\"eventId\":\"EVT-2\"}",
            },
        )
        self.assertEqual(blocked_sign.status_code, 409)

        # Historical signature can still be verified against retained revoked key.
        hist_res = self.client.post(
            "/api/verify",
            json={
                "keyId": "ORG-1-KEY-1",
                "algorithm": "ML-DSA-65",
                "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
                "canonicalPayload": "{\"eventId\":\"EVT-1\"}",
                "signatureBase64": sig_b64,
            },
        )
        self.assertTrue(hist_res.json()["valid"])
        self.assertEqual(hist_res.json()["status"], "VALID_HISTORICAL_REVOKED_KEY")


if __name__ == "__main__":
    unittest.main()

