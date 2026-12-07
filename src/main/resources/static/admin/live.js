(function () {
    'use strict';

    var badge = document.getElementById('live-badge');
    var url = document.body.getAttribute('data-events-url');
    if (!url || !window.EventSource) {
        return;
    }

    var ACTIONS = ['CREATE', 'UPDATE', 'DELETE', 'RESTORE', 'PURGE'];

    function setConnected(connected) {
        if (!badge) {
            return;
        }
        badge.textContent = badge.getAttribute(connected ? 'data-text-on' : 'data-text-off');
        badge.classList.toggle('live-on', connected);
        badge.classList.toggle('live-off', !connected);
    }

    function flash(element) {
        var row = element.closest('tr') || element;
        row.classList.remove('flash-row');
        void row.offsetWidth;
        row.classList.add('flash-row');
    }

    function updateField(entityId, field, value) {
        if (value === undefined || value === null) {
            return;
        }
        var selector = '[data-entity-id="' + entityId + '"] [data-field="' + field + '"], '
            + '[data-entity-id="' + entityId + '"][data-field="' + field + '"]';
        document.querySelectorAll(selector).forEach(function (element) {
            if (element.textContent !== String(value)) {
                element.textContent = value;
                flash(element);
            }
        });
    }

    function onChange(message) {
        var change;
        try {
            change = JSON.parse(message.data);
        } catch (ignored) {
            return;
        }
        if (!change || !change.entityId) {
            return;
        }
        updateField(change.entityId, 'name', change.name);
        updateField(change.entityId, 'stock', change.stock);
    }

    var source;
    try {
        source = new EventSource(url);
    } catch (ignored) {
        return;
    }
    source.onopen = function () { setConnected(true); };
    source.onerror = function () { setConnected(false); };
    ACTIONS.forEach(function (action) { source.addEventListener(action, onChange); });
    source.onmessage = onChange;
})();
