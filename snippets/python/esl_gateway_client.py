"""esl_gateway_client.py — direct client for a Rainus / InforTab ESL gateway.

HTTP Basic auth, JSON in/out; reachable only from the gateway LAN.
Requires: requests
"""
from __future__ import annotations
import re
from typing import Any, Optional
import requests


def normalize_mac(raw: str) -> str:
    """Strip ONLY ':'/'-' and uppercase. Gateway MACs may contain non-hex chars."""
    return re.sub(r"[:-]", "", raw or "").upper()


class EslGatewayClient:
    def __init__(self, base_url: str, username: str = "admin",
                 password: str = "<password>", store_code: str = "<store-code>",
                 timeout: float = 8.0) -> None:
        self.base = base_url.rstrip("/")
        self.auth = (username, password)
        self.store = store_code
        self.timeout = timeout

    def _call(self, method: str, path: str, json_body: Any = None, timeout: Optional[float] = None) -> Any:
        resp = requests.request(method, f"{self.base}{path}", auth=self.auth,
                                json=json_body, timeout=timeout or self.timeout,
                                headers={"Accept": "application/json"})
        resp.raise_for_status()
        return resp.json() if resp.text else None

    def status(self) -> bool:
        try:
            self._call("GET", "/api/status/gw"); return True
        except Exception:
            return False

    def list_tags(self) -> list[dict]:
        data = self._call("GET", "/api/tag/status/0") or {}
        rows = data.get("data") or data.get("tagList") or []
        out = []
        for t in rows if isinstance(rows, list) else []:
            mac = str(t.get("tagMac") or t.get("mac") or "").upper()
            if not mac:
                continue
            out.append({
                "mac": mac, "prCode": str(t.get("prCode") or ""),
                "layoutId": t.get("layoutId"), "tagType": t.get("tagType"),
                "battery": t.get("battery"), "temperature": t.get("temperature"),
                "rssi": t.get("rssi"), "status": t.get("result") or t.get("status"),
                "last_modified": t.get("last_modified"),
            })
        return out

    def upsert_product(self, *, layout_id: Optional[str], pr_code: str,
                       second_code: str, pr_info: list[str], nfc: str = "") -> Optional[str]:
        """Returns the gateway taskId (chain into assign) or None. Fails closed."""
        try:
            data = self._call("POST", "/api/product", {
                "taskId": -1, "priorTaskId": -1, "storeCode": self.store,
                "product": [{"layoutId": layout_id, "prCode": pr_code,
                             "secondCode": second_code, "prInfo": pr_info, "nfc": nfc}],
            }) or {}
        except Exception:
            return None
        result = data.get("result")
        task = (data.get("data") or {}).get("taskId") if isinstance(data.get("data"), dict) else None
        task = task if task is not None else data.get("taskId")
        if result == "error" or (result != "ok" and task is None):
            return None
        return "-1" if task is None else str(task)

    def assign_tag(self, tag_mac: str, pr_code: str, prior_task_id: str = "-1") -> bool:
        try:
            prior = float(prior_task_id) if str(prior_task_id).lstrip("-").replace(".", "").isdigit() else -1
            data = self._call("POST", "/api/tag/assign", {
                "priorTaskId": prior, "storeCode": self.store,
                "tagList": [{"tagMac": normalize_mac(tag_mac), "prCode": pr_code}],
            }) or {}
            return data.get("result", "ok") != "error"
        except Exception:
            return False

    def wipe_tag(self, tag_mac: str) -> bool:
        return self.assign_tag(tag_mac, "")

    def led(self, pr_code: str, state: int = 1, brightness: int = 1,
            speed: int = 0, duration_min: int = 1) -> bool:
        """state 0=off 1=red 2=green 3=blue; brightness 0-2; speed 0-2; duration MIN."""
        try:
            data = self._call("POST", "/api/tag/led", {
                "taskId": -1, "priorTaskId": -1,
                "product": [{"prCode": pr_code, "ledState": state, "ledBrightness": brightness,
                             "blinkingSpeed": speed, "duration": duration_min}],
            }) or {}
            return data.get("result", "ok") != "error"
        except Exception:
            return False

    def push_to_tag(self, tag_mac: str, *, layout_id: Optional[str], pr_code: str,
                    second_code: str, pr_info: list[str], nfc: str = "") -> bool:
        task = self.upsert_product(layout_id=layout_id, pr_code=pr_code,
                                   second_code=second_code, pr_info=pr_info, nfc=nfc)
        if task is None:
            return False
        return self.assign_tag(tag_mac, pr_code, task)
