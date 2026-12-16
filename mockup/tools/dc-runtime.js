/*
 * Minimal standalone runtime for the mockup.
 *
 * The mockup is authored as a Design Component (.dc.html) so it can live on a
 * design canvas. This file renders the same template outside the canvas:
 * {{path}} holes, <sc-for>, <sc-if>, on* event handlers and <helmet>.
 * Each setState re-renders the template and patches the live DOM in place, so
 * elements under the finger are never swapped out mid-tap.
 */
(function () {
  'use strict';

  var SVG_NS = 'http://www.w3.org/2000/svg';
  var HOLE = /\{\{\s*([^}]+?)\s*\}\}/g;
  var WHOLE = /^\{\{\s*([^}]+?)\s*\}\}$/;
  var BOOL_PROPS = { disabled: 1, checked: 1, hidden: 1 };

  function lookup(path, scope) {
    if (path === 'true') return true;
    if (path === 'false') return false;
    if (/^-?\d+(\.\d+)?$/.test(path)) return Number(path);
    var parts = path.split('.');
    var v = scope;
    for (var i = 0; i < parts.length; i++) {
      if (v == null) return undefined;
      v = v[parts[i]];
    }
    return v;
  }

  function interp(str, scope) {
    return str.replace(HOLE, function (_, p) {
      var v = lookup(p, scope);
      return v == null ? '' : String(v);
    });
  }

  function child(scope, name, value, index) {
    var s = Object.create(scope);
    s[name] = value;
    s.$index = index;
    return s;
  }

  function renderChildren(nodes, scope, parent, inSvg) {
    for (var i = 0; i < nodes.length; i++) renderNode(nodes[i], scope, parent, inSvg);
  }

  function renderNode(node, scope, parent, inSvg) {
    if (node.nodeType === 3) {
      parent.appendChild(document.createTextNode(interp(node.nodeValue, scope)));
      return;
    }
    if (node.nodeType !== 1) return;
    var tag = node.tagName.toLowerCase();
    var kids = node.content ? node.content.childNodes : node.childNodes;

    if (tag === 'sc-for') {
      var list = lookup((node.getAttribute('list') || '').replace(/[{}\s]/g, ''), scope) || [];
      var as = node.getAttribute('as') || 'item';
      for (var j = 0; j < list.length; j++) renderChildren(kids, child(scope, as, list[j], j), parent, inSvg);
      return;
    }
    if (tag === 'sc-if') {
      if (lookup((node.getAttribute('value') || '').replace(/[{}\s]/g, ''), scope)) renderChildren(kids, scope, parent, inSvg);
      return;
    }
    if (tag === 'helmet') return;

    var svg = inSvg || tag === 'svg';
    var el = svg ? document.createElementNS(SVG_NS, node.tagName) : document.createElement(tag);
    for (var a = 0; a < node.attributes.length; a++) {
      var attr = node.attributes[a];
      if (attr.name.indexOf('hint-') === 0) continue;
      var m = WHOLE.exec(attr.value);
      if (m) {
        var v = lookup(m[1], scope);
        if (/^on/i.test(attr.name)) {
          if (typeof v === 'function') {
            var ev = attr.name.slice(2).toLowerCase();
            if (ev === 'change' && tag === 'input') ev = 'input';
            (el.__h || (el.__h = {}))[ev] = v;
          }
        } else if (BOOL_PROPS[attr.name]) {
          if (v) el.setAttribute(attr.name, '');
        } else if (attr.name === 'value' && tag === 'input') {
          el.value = v == null ? '' : String(v);
        } else if (v != null && v !== false) {
          el.setAttribute(attr.name, String(v));
        }
      } else {
        el.setAttribute(attr.name, interp(attr.value, scope));
      }
    }
    renderChildren(kids, scope, el, svg);
    parent.appendChild(el);
  }


  function syncAttrs(o, n) {
    var i;
    for (i = o.attributes.length - 1; i >= 0; i--) {
      var name = o.attributes[i].name;
      if (!n.hasAttribute(name)) o.removeAttribute(name);
    }
    for (i = 0; i < n.attributes.length; i++) {
      var a = n.attributes[i];
      if (o.getAttribute(a.name) !== a.value) o.setAttribute(a.name, a.value);
    }
  }

  function morphChildren(oldP, newP) {
    var next = Array.prototype.slice.call(newP.childNodes);
    for (var i = 0; i < next.length; i++) {
      var o = oldP.childNodes[i];
      var n = next[i];
      if (!o) { oldP.appendChild(n); continue; }
      if (o.nodeType !== n.nodeType || o.nodeName !== n.nodeName) { oldP.replaceChild(n, o); continue; }
      if (o.nodeType === 3) { if (o.nodeValue !== n.nodeValue) o.nodeValue = n.nodeValue; continue; }
      syncAttrs(o, n);
      o.__h = n.__h;
      if (o.tagName === 'INPUT') {
        if (o.value !== n.value && document.activeElement !== o) o.value = n.value;
        o.disabled = n.hasAttribute('disabled');
      } else if (o.tagName === 'BUTTON') {
        o.disabled = n.hasAttribute('disabled');
      }
      morphChildren(o, n);
    }
    while (oldP.childNodes.length > next.length) oldP.removeChild(oldP.lastChild);
  }

  function DCLogic(props) {
    this.props = props || {};
    this.state = {};
  }
  DCLogic.prototype.setState = function (patch) {
    var next = typeof patch === 'function' ? patch(this.state, this.props) : patch;
    this.state = Object.assign({}, this.state, next);
    if (this.__schedule) this.__schedule();
  };
  DCLogic.prototype.forceUpdate = function () { if (this.__schedule) this.__schedule(); };
  window.DCLogic = DCLogic;

  function boot() {
    var tpl = document.getElementById('dc');
    var mount = document.getElementById('app');
    var script = document.querySelector('script[data-dc-script]');
    if (!tpl || !mount || !script) return;

    var helmet = tpl.content.querySelector('helmet');
    if (helmet) Array.prototype.forEach.call(helmet.children, function (n) { document.head.appendChild(n.cloneNode(true)); });

    var defs = {};
    try { defs = JSON.parse(script.getAttribute('data-props') || '{}'); } catch (e) {}
    var props = {};
    Object.keys(defs).forEach(function (k) { if (k.charAt(0) !== '$' && 'default' in defs[k]) props[k] = defs[k].default; });

    var Component = new Function('DCLogic', script.textContent + '\nreturn Component;')(DCLogic);
    var comp = new Component(props);
    var nodes = Array.prototype.filter.call(tpl.content.childNodes, function (n) {
      return !(n.nodeType === 1 && n.tagName.toLowerCase() === 'helmet');
    });

    var queued = false;
    function render() {
      queued = false;
      var frag = document.createDocumentFragment();
      renderChildren(nodes, comp.renderVals(), frag, false);
      morphChildren(mount, frag);
    }
    ['click', 'input', 'change', 'contextmenu', 'pointerdown', 'pointerup'].forEach(function (type) {
      mount.addEventListener(type, function (e) {
        for (var n = e.target; n && n !== mount; n = n.parentNode) {
          if (n.__h && n.__h[type]) { n.__h[type](e); return; }
        }
      });
    });
    comp.__schedule = function () { if (!queued) { queued = true; requestAnimationFrame(render); } };
    render();
    if (comp.componentDidMount) comp.componentDidMount();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
