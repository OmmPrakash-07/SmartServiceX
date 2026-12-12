<?php

header("Content-Type: application/json");

if (($_SERVER["REQUEST_URI"] ?? "/") === "/health") {
    echo json_encode(["status" => "healthy"]);
    exit;
}

echo json_encode([
    "service" => "SmartServiceX PHP Reporting Service",
    "status" => "running"
]);
