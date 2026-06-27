#!/usr/bin/env python3
"""Minimal Partron ESL Admin client (Python stdlib only).

Holds the Flask session cookie like a service account and wraps the core
gateway endpoints: auth, the fleet/status feed, the gateway scan trigger,
product upsert, WYSIWYG preview, and a deliver-confirm poller.

Auth is a signed session cookie only -- no API token, no CSRF. Re-login on 302.

Env:
  ESL_HOST  base URL of the ESL Admin app, e.g. http://<gateway-ip>
  ESL_USER  admin   (Partron factory default -- change it)
  ESL_PASS  1234    (Partron factory default -- change it)
"""
import os
import json
import time
import urllib.request
import urllib.parse
import http.cookiejar


class ESLClient:
    def __init__(self, host=None, user=None, password=None):
        self.host = (host or os.environ.get("ESL_HOST", "http://<gateway-ip>")).rstrip("/")
        self.user = user or os.environ.get("ESL_USER", "admin")
        self.password = password or os.environ.get("ESL_PASS", "1234")
        self._cj = http.cookiejar.CookieJar()
        self._opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self._cj))

    # --- transport -------------------------------------------------------
    def login(self):
        body = urllib.parse.urlencode(
            {"id": self.user, "password": self.password, "next": ""}
        ).encode()
        self._opener.open(self.host + "/view/login", data=body, timeout=15).read()
        return self

    def _get(self, path, _retry=True):
        try:
            return self._opener.open(self.host + path, timeout=20).read().decode()
        except Exception:
            if _retry:                      # cookie expired -> 302 -> re-auth once
                self.login()
                return self._get(path, _retry=False)
            raise

    def _post_json(self, path, obj, _retry=True):
        data = json.dumps(obj).encode()
        req = urllib.request.Request(
            self.host + path, data=data, headers={"Content-Type": "application/json"}
        )
        try:
            return self._opener.open(req, timeout=30).read().decode()
        except Exception:
            if _retry:
                self.login()
                return self._post_json(path, obj, _retry=False)
            raise

    # --- API -------------------------------------------------------------
    def server_time(self):
        """{'unixTime': int, 'is_started_tag_statue': bool} -- bool is true while a scan runs."""
        return json.loads(self._get("/api/server/time"))

    def fleet(self):
        """The jqGrid feed: the whole fleet, with BOTH full MAC (tag_mac) and short barcode."""
        raw = self._get(
            "/view/status/tag/json?_search=false&nd=1&rows=100000&page=1&sidx=&sord=asc"
        )
        return json.loads(raw).get("rows", [])

    def status(self, cursor=0):
        """Cursor status feed. cursor 0 = everything; pass back lastTaskId (a float epoch) for deltas."""
        return json.loads(self._get(f"/api/tag/status/{cursor}"))

    def gw_scan(self, tag_list=None, cmd=2):
        """Trigger a collection. cmd 0=status check, 1=battery, 2=G/W scan (discover tags).
        Empty tag_list with cmd=2 = fleet-wide scan. Returns acceptance (queued), not completion."""
        return json.loads(
            self._post_json("/api/tag/status/check", {"cmd": cmd, "tagList": tag_list or []})
        )

    def scan_stop(self):
        return self._post_json("/api/tag/status/check/stop", {})

    def preview(self, row):
        """WYSIWYG: returns the exact base64 BMP the tag will show. No push. `row` is a positional array."""
        return json.loads(self._post_json("/view/make/image/list", row))["data"][0]

    def upsert(self, rows):
        """Create/update products. `rows` is a list of positional arrays (array-of-arrays).
        {'result':'ok'} means QUEUED, not displayed -- confirm via wait_for()."""
        return json.loads(self._post_json("/view/update/product", rows))

    def wait_for(self, pr_codes, timeout=240, interval=5):
        """Poll the status feed until each prCode reaches 'ok' (delivered) or timeout.

        'ng' and 'req_only2' are NON-terminal during a push (lifecycle ng -> req_only2 -> ok,
        gated by the tag waking). We keep polling and report the last-seen result at timeout.
        Returns {prCode: 'ok' | 'ng' | 'req_only2' | 'timeout'}.
        """
        want = {p.split(" (")[0] for p in pr_codes}
        out = {}
        deadline = time.monotonic() + timeout
        while want and time.monotonic() < deadline:
            by = {x["prCode"].split(" (")[0]: x for x in self.status(0)["tagList"]}
            for p in list(want):
                x = by.get(p)
                if not x:
                    continue
                out[p] = x["result"]            # remember last-seen state
                if x["result"] == "ok":
                    want.discard(p)             # delivered -- terminal success
            if want:
                time.sleep(interval)
        for p in want:
            out.setdefault(p, "timeout")
        return out


if __name__ == "__main__":
    c = ESLClient().login()
    print("server time:", c.server_time())
    print("fleet size:", len(c.fleet()))
