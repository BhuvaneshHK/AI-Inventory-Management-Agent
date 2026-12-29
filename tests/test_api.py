import pandas as pd
import pytest

import api

# Fixed sample data standing in for the real model output.
SAMPLE = pd.DataFrame([
    {"date": "2024-01-01", "Store_id": "S001", "Product_id": "P0001", "Category": "Toys",
     "Inventory_level": 100, "Predicted_Demand": 80.0, "Days_Of_Cover": 1.25,
     "Reorder_Suggested": True, "Suggested_Reorder_Qty": 140},
    {"date": "2024-01-01", "Store_id": "S001", "Product_id": "P0002", "Category": "Clothing",
     "Inventory_level": 300, "Predicted_Demand": 100.0, "Days_Of_Cover": 3.0,
     "Reorder_Suggested": False, "Suggested_Reorder_Qty": 0},
    {"date": "2024-01-01", "Store_id": "S002", "Product_id": "P0001", "Category": "Toys",
     "Inventory_level": 60, "Predicted_Demand": 50.0, "Days_Of_Cover": 1.2,
     "Reorder_Suggested": True, "Suggested_Reorder_Qty": 90},
])


@pytest.fixture
def client(monkeypatch):
    # Replace the real model and database call so the tests need neither.
    monkeypatch.setattr(api, "generate_reorder_suggestions", lambda: SAMPLE.copy())
    api.app.config["TESTING"] = True
    return api.app.test_client()


def test_health_returns_ok(client):
    response = client.get("/health")
    assert response.status_code == 200
    assert response.get_json() == {"status": "ok"}


def test_reorder_suggestions_returns_all_rows(client):
    response = client.get("/reorder-suggestions")
    assert response.status_code == 200
    assert len(response.get_json()) == 3


def test_only_flagged_filters_out_unflagged_rows(client):
    rows = client.get("/reorder-suggestions?only_flagged=true").get_json()
    assert len(rows) == 2
    assert all(row["Reorder_Suggested"] for row in rows)


def test_store_filter_returns_only_that_store(client):
    rows = client.get("/reorder-suggestions?store_id=S002").get_json()
    assert len(rows) == 1
    assert rows[0]["Store_id"] == "S002"


def test_forecast_returns_one_record(client):
    response = client.get("/forecast?store_id=S001&product_id=P0001")
    assert response.status_code == 200
    assert response.get_json()["Product_id"] == "P0001"


def test_forecast_without_parameters_returns_400(client):
    assert client.get("/forecast").status_code == 400


def test_forecast_for_unknown_item_returns_404(client):
    assert client.get("/forecast?store_id=S999&product_id=P9999").status_code == 404
