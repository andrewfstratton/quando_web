// WebSocket client with auto-reconnect.
// Usage:
//   const ws = new WSClient("ws://host:port/ws");
//   ws.onmessage = (data) => { console.log(data); };
//   ws.onopen = () => { console.log("connected"); };
//   ws.onerror = (err) => { console.error(err); };
//   ws.onclose = () => { console.log("disconnected"); };
//   ws.send({ action: "press", keys: ["A"] });
//   ws.connect();

class WSClient {
  constructor(url) {
    this.url = url;
    this.ws = null;
    this.onmessage = null;
    this.onopen = null;
    this.onerror = null;
    this.onclose = null;
    this._reconnectTimer = null;
    this._reconnectDelay = 1000;
    this._maxReconnectDelay = 30000;
  }

  connect() {
    if (this.ws && (this.ws.readyState === WebSocket.CONNECTING || this.ws.readyState === WebSocket.OPEN)) {
      return;
    }
    this.ws = new WebSocket(this.url);
    this.ws.onmessage = (event) => {
      try {
        const data = JSON.parse(event.data);
        if (this.onmessage) this.onmessage(data);
      } catch {
        // Ignore non-JSON messages
      }
    };
    this.ws.onopen = () => {
      this._reconnectDelay = 1000; // Reset on successful connect
      if (this.onopen) this.onopen();
    };
    this.ws.onclose = (event) => {
      if (this.onclose) this.onclose(event);
      this.ws = null;
      this._scheduleReconnect();
    };
    this.ws.onerror = (event) => {
      if (this.onerror) this.onerror(event);
    };
  }

  send(data) {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) {
      return new Error("WebSocket is not connected");
    }
    this.ws.send(JSON.stringify(data));
    return null;
  }

  get connected() {
    return this.ws !== null && this.ws.readyState === WebSocket.OPEN;
  }

  _scheduleReconnect() {
    if (this._reconnectTimer) clearTimeout(this._reconnectTimer);
    this._reconnectTimer = setTimeout(() => {
      this._reconnectTimer = null;
      this.connect();
      this._reconnectDelay = Math.min(this._reconnectDelay * 2, this._maxReconnectDelay);
    }, this._reconnectDelay);
  }

  close() {
    if (this._reconnectTimer) {
      clearTimeout(this._reconnectTimer);
      this._reconnectTimer = null;
    }
    if (this.ws) {
      this.ws.close();
      this.ws = null;
    }
  }
}
