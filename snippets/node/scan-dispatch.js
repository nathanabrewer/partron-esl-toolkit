// LIFO scan bus: only the top-most registered handler gets a scan, so an open
// modal intercepts scans without the screen beneath also reacting.
class ScanBus {
  constructor() { this._stack = []; }
  register(handler) {                 // call on mount/open
    this._stack.push(handler);
    return { cancel: () => { const i = this._stack.indexOf(handler);
      if (i >= 0) this._stack.splice(i, 1); } };   // call on dispose/close
  }
  dispatch(code) {                    // feed every transport (wedge/serial/intent) here
    const c = (code || "").trim();
    if (!c || this._stack.length === 0) return;
    this._stack[this._stack.length - 1](c);
  }
}

// Namespaced command router: `PREFIX:arg` (e.g. DRAWER:121) is a command; a bare
// number is indistinguishable from a UPC, so ONLY namespaced tokens are commands.
class InputCommandRouter {
  constructor() { this._handlers = new Map(); }
  register(prefix, handler) { this._handlers.set(prefix.toUpperCase(), handler); }
  async handle(raw, ctx) {            // returns true if consumed
    const code = (raw || "").trim();
    const idx = code.indexOf(":");
    if (idx <= 0) return false;       // no namespace -> not a command
    const h = this._handlers.get(code.slice(0, idx).toUpperCase());
    if (!h) return false;
    try { return await h(code.slice(idx + 1).trim(), ctx); }
    catch { return false; }           // a buggy handler must never swallow a scan
  }
}

module.exports = { ScanBus, InputCommandRouter };
