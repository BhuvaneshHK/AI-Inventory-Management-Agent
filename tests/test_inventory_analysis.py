import numpy as np
import pandas as pd

from Inventory_Analysis import (
    COVER_THRESHOLD_DAYS,
    TARGET_COVER_DAYS,
    compute_suggestions,
)


class FakeModel:
    """Stands in for the trained pipeline: returns preset predictions whatever the input."""

    def __init__(self, predictions):
        self.predictions = np.array(predictions, dtype=float)

    def predict(self, X):
        return self.predictions


def snapshot(inventory_levels):
    """Builds a small stock snapshot with the columns compute_suggestions expects."""
    n = len(inventory_levels)
    return pd.DataFrame({
        "date": ["2024-01-01"] * n,
        "Store_id": ["S001"] * n,
        "Product_id": [f"P{i:04d}" for i in range(n)],
        "Category": ["Toys"] * n,
        "price": [10.0] * n,
        "Discount": [0.0] * n,
        "Holiday_Promotion": [0] * n,
        "Inventory_level": inventory_levels,
        "Weather_Condition": ["Sunny"] * n,
        "Seasonality": ["Winter"] * n,
    })


def test_low_cover_is_flagged_and_high_cover_is_not():
    # Cover is 1.25 days (low) and 3.0 days (comfortable), so the threshold must sit between them.
    assert 1.25 < COVER_THRESHOLD_DAYS < 3.0
    result = compute_suggestions(snapshot([100, 300]), FakeModel([80, 100]))
    assert result["Reorder_Suggested"].tolist() == [True, False]


def test_reorder_quantity_tops_stock_up_to_target_cover():
    result = compute_suggestions(snapshot([100]), FakeModel([80]))
    assert result["Suggested_Reorder_Qty"].iloc[0] == round(TARGET_COVER_DAYS * 80 - 100)


def test_reorder_quantity_is_never_negative():
    result = compute_suggestions(snapshot([1000]), FakeModel([10]))
    assert result["Suggested_Reorder_Qty"].iloc[0] == 0


def test_negative_predictions_are_clipped_to_zero():
    result = compute_suggestions(snapshot([50]), FakeModel([-5.0]))
    assert result["Predicted_Demand"].iloc[0] == 0


def test_zero_demand_does_not_divide_by_zero():
    result = compute_suggestions(snapshot([50]), FakeModel([0.0]))
    assert np.isfinite(result["Days_Of_Cover"].iloc[0])
    assert not result["Reorder_Suggested"].iloc[0]


def test_output_has_expected_columns_and_input_is_not_modified():
    df = snapshot([100])
    original_columns = list(df.columns)
    result = compute_suggestions(df, FakeModel([80]))
    assert list(result.columns) == [
        "date", "Store_id", "Product_id", "Category", "Inventory_level",
        "Predicted_Demand", "Days_Of_Cover", "Reorder_Suggested", "Suggested_Reorder_Qty",
    ]
    assert list(df.columns) == original_columns
