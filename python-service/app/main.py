import os
import secrets
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel

from app.classifier import classify_complaint


app = FastAPI(
    title="SmartServiceX AI Service",
    description="Complaint classification and priority service",
    version="1.0.0"
)


class ComplaintRequest(BaseModel):
    title: str
    description: str


@app.get("/")
def root():
    return {
        "message": "SmartServiceX AI Service is running"
    }


@app.get("/health")
def health():
    return {"status": "healthy"}


@app.post("/api/classify")
def classify(request: ComplaintRequest, x_internal_service_token: str | None = Header(default=None)):
    expected = os.getenv("INTERNAL_SERVICE_TOKEN", "")
    if not expected or not x_internal_service_token or not secrets.compare_digest(expected, x_internal_service_token):
        raise HTTPException(status_code=401, detail="Unauthorized")

    result = classify_complaint(
        request.title,
        request.description
    )

    return {
        "title": request.title,
        "description": request.description,
        **result
    }
