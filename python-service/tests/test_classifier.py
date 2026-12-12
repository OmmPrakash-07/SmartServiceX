import os

from fastapi.testclient import TestClient

from app.main import app


client = TestClient(app)
TOKEN = "test-only-token"


def setup_module():
    os.environ["INTERNAL_SERVICE_TOKEN"] = TOKEN


def test_classifies_payment_and_urgent_priority():
    response = client.post(
        "/api/classify",
        headers={"X-Internal-Service-Token": TOKEN},
        json={"title": "Payment charged twice", "description": "urgent duplicate payment"},
    )
    assert response.status_code == 200
    assert response.json()["category"] == "Payment"
    assert response.json()["priority"] == "CRITICAL"


def test_requires_internal_token():
    response = client.post("/api/classify", json={"title": "Network", "description": "slow"})
    assert response.status_code == 401


def test_rejects_invalid_input():
    response = client.post(
        "/api/classify",
        headers={"X-Internal-Service-Token": TOKEN},
        json={"title": "", "description": 12},
    )
    assert response.status_code == 422
