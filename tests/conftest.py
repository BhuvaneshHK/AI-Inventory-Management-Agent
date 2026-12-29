import sys
from pathlib import Path

# Lets the tests import Inventory_Analysis and api from the AI folder.
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "AI"))
