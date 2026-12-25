(() => {
    const app = document.getElementById('ordering-app');
    if (!app) return;

    const restaurantId = app.dataset.restaurantId;
    const tableId = app.dataset.tableId;
    const tableNumber = app.dataset.tableNumber;
    const notice = document.getElementById('notice');
    const token = readTableToken();
    const state = {
        menu: null,
        itemsByCode: new Map(),
        duplicateCodes: new Set(),
        session: null,
        canOrder: false,
        selectedItem: null,
        quantity: 1,
        guests: null,
        basket: new Map(),
        currency: 'USD',
        pendingIdempotencyKey: null
    };

    document.getElementById('table-number').textContent = tableNumber;
    document.querySelectorAll('.table-number-value').forEach(element => element.textContent = tableNumber);
    if (!token) showNotice('This QR link is missing its table credential. Please scan the QR code on the table again.', true);

    function readTableToken() {
        const fragment = window.location.hash.slice(1);
        const params = new URLSearchParams(fragment);
        const credential = params.get('token') || (fragment.startsWith('v') ? fragment : null);
        if (fragment) window.history.replaceState(null, document.title, window.location.pathname + window.location.search);
        return credential;
    }

    function setScreen(name) {
        document.querySelectorAll('[data-screen]').forEach(screen => {
            screen.hidden = screen.dataset.screen !== name;
        });
        const step = name === 'welcome' ? 1
            : name === 'party' ? 2
                : name === 'complete' ? 4 : 3;
        document.querySelectorAll('[data-step]').forEach(element => {
            element.classList.toggle('active', Number(element.dataset.step) <= step);
        });
        hideNotice();
        window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    function showNotice(message, isError = false) {
        notice.textContent = message;
        notice.classList.toggle('error', isError);
        notice.hidden = false;
    }

    function hideNotice() {
        notice.hidden = true;
        notice.textContent = '';
        notice.classList.remove('error');
    }

    async function request(path, options = {}) {
        const headers = new Headers(options.headers || {});
        headers.set('X-Table-Token', token);
        if (options.body) headers.set('Content-Type', 'application/json');
        const response = await fetch(path, { ...options, headers });
        const body = await response.json().catch(() => null);
        if (!response.ok) {
            const message = body?.message || body?.detail || 'The request could not be completed. Please try again.';
            throw new Error(message);
        }
        return body;
    }

    function apiError(error) {
        showNotice(error instanceof Error ? error.message : 'Something went wrong. Please try again.', true);
    }

    function formatMoney(amount, currency = state.currency) {
        const value = Number(amount || 0);
        try {
            return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(value);
        } catch {
            return `${value.toFixed(2)} ${currency}`;
        }
    }

    function confirmAction(title, message, action, affirmativeLabel = 'Yes') {
        const dialog = document.getElementById('confirm-dialog');
        const yes = document.getElementById('confirm-yes');
        document.getElementById('confirm-title').textContent = title;
        document.getElementById('confirm-message').textContent = message;
        yes.textContent = affirmativeLabel;
        yes.disabled = false;
        dialog.showModal();
        document.getElementById('confirm-no').onclick = () => dialog.close();
        yes.onclick = async () => {
            yes.disabled = true;
            try {
                await action();
                if (dialog.open) dialog.close();
            } catch (error) {
                if (dialog.open) dialog.close();
                apiError(error);
            } finally {
                yes.disabled = false;
            }
        };
    }

    async function startSession() {
        if (!token) throw new Error('This QR link is missing its table credential. Please scan the QR code on the table again.');
        const menu = await request(`/api/v1/restaurants/${encodeURIComponent(restaurantId)}/menu`, { method: 'GET', headers: { 'X-Table-Token': token } });
        state.menu = menu;
        state.currency = menu.currencyCode || 'USD';
        indexMenuItems(menu);
        const session = await request(`/api/v1/restaurants/${encodeURIComponent(restaurantId)}/tables/${encodeURIComponent(tableId)}/sessions`, {
            method: 'POST',
            body: JSON.stringify({ guestCount: state.guests })
        });
        state.session = session;
        state.canOrder = session.status === 'OPEN';
        document.getElementById('quick-nav').hidden = false;
        document.querySelector('.quick-nav [data-view="code"]').disabled = !state.canOrder;
        document.getElementById('history-add-more').hidden = !state.canOrder;
        document.getElementById('order-more').hidden = !state.canOrder;
        if (!state.canOrder) {
            await showOrderHistory();
            showNotice(`This table session is ${String(session.status || 'not open').toLowerCase()} and cannot accept additional orders. Please ask staff for help.`);
            return;
        }
        setScreen('code');
        if (session.guestCount && session.guestCount !== state.guests) {
            showNotice(`Continuing this table's existing session for ${session.guestCount} guests.`);
        }
        document.getElementById('item-code').focus({ preventScroll: true });
    }

    function indexMenuItems(menu) {
        state.itemsByCode.clear();
        state.duplicateCodes.clear();
        for (const category of menu.categories || []) {
            for (const item of category.items || []) {
                const code = String(item.sku || '').trim();
                if (!/^\d+$/.test(code)) continue;
                if (state.itemsByCode.has(code)) state.duplicateCodes.add(code);
                else state.itemsByCode.set(code, item);
            }
        }
    }

    function findItem() {
        if (!state.canOrder) return;
        const code = document.getElementById('item-code').value.trim();
        if (!/^\d+$/.test(code)) {
            showNotice('Enter the numeric item number printed in the menu.', true);
            return;
        }
        if (state.duplicateCodes.has(code)) {
            showNotice(`Item number ${code} is assigned to more than one menu item. Please ask the restaurant to correct its menu setup.`, true);
            return;
        }
        const item = state.itemsByCode.get(code);
        if (!item) {
            showNotice(`Item number ${code} was not found or is unavailable. Check the number and try again.`, true);
            return;
        }
        if ((item.modifierGroups || []).some(group => Number(group.minSelect) > 0)) {
            showNotice('This item needs an option that is not available in the number-entry flow. Please ask staff for help.', true);
            return;
        }
        state.selectedItem = item;
        state.quantity = 1;
        document.getElementById('selected-item-name').textContent = item.name;
        document.getElementById('selected-item-code').textContent = `Menu item ${code}`;
        document.getElementById('selected-item-price').textContent = `${formatMoney(item.price)} each`;
        document.getElementById('quantity-value').textContent = '1';
        setScreen('quantity');
    }

    function changeQuantity(amount) {
        state.quantity = Math.max(1, Math.min(100, state.quantity + amount));
        document.getElementById('quantity-value').textContent = String(state.quantity);
    }

    function addSelectedItem() {
        if (!state.canOrder) return;
        const item = state.selectedItem;
        if (!item) return;
        const existing = state.basket.get(item.id);
        const nextQuantity = (existing?.quantity || 0) + state.quantity;
        if (!existing && state.basket.size >= 50) {
            showNotice('The basket can contain up to 50 different menu items.', true);
            return;
        }
        if (nextQuantity > 100) {
            showNotice('The maximum quantity for one menu item is 100.', true);
            return;
        }
        state.basket.set(item.id, { item, quantity: nextQuantity });
        state.pendingIdempotencyKey = null;
        renderBasket();
        document.getElementById('item-code').value = '';
        setScreen('basket');
    }

    function basketCount() {
        return [...state.basket.values()].reduce((total, entry) => total + entry.quantity, 0);
    }

    function basketSubtotal() {
        return [...state.basket.values()].reduce((total, entry) => total + Number(entry.item.price) * entry.quantity, 0);
    }

    function renderBasket() {
        const container = document.getElementById('basket-items');
        container.replaceChildren();
        for (const [id, entry] of state.basket) {
            const line = document.createElement('div');
            line.className = 'basket-line';
            const description = document.createElement('div');
            const name = document.createElement('div');
            name.className = 'basket-line-name';
            name.textContent = entry.item.name;
            const price = document.createElement('div');
            price.className = 'basket-line-price';
            price.textContent = `${formatMoney(entry.item.price)} each`;
            description.append(name, price);

            const controls = document.createElement('div');
            controls.className = 'line-controls';
            const minus = document.createElement('button');
            minus.type = 'button';
            minus.textContent = '−';
            minus.setAttribute('aria-label', `Decrease ${entry.item.name}`);
            minus.onclick = () => updateBasketQuantity(id, -1);
            const quantity = document.createElement('output');
            quantity.textContent = String(entry.quantity);
            const plus = document.createElement('button');
            plus.type = 'button';
            plus.textContent = '+';
            plus.setAttribute('aria-label', `Increase ${entry.item.name}`);
            plus.onclick = () => updateBasketQuantity(id, 1);
            controls.append(minus, quantity, plus);
            line.append(description, controls);
            container.append(line);
        }

        const count = basketCount();
        document.getElementById('basket-count').textContent = `${count} ${count === 1 ? 'item' : 'items'}`;
        document.getElementById('basket-subtotal').textContent = formatMoney(basketSubtotal());
        const badge = document.getElementById('nav-basket-count');
        badge.textContent = String(count);
        badge.hidden = count === 0;
        document.getElementById('submit-order').disabled = count === 0;
    }

    function updateBasketQuantity(id, change) {
        const entry = state.basket.get(id);
        if (!entry) return;
        const nextQuantity = entry.quantity + change;
        if (nextQuantity <= 0) state.basket.delete(id);
        else if (nextQuantity <= 100) state.basket.set(id, { ...entry, quantity: nextQuantity });
        state.pendingIdempotencyKey = null;
        renderBasket();
    }

    async function submitOrder() {
        if (!state.canOrder || !state.session || state.basket.size === 0) return;
        if (!state.pendingIdempotencyKey) state.pendingIdempotencyKey = createRequestKey();
        const submitButton = document.getElementById('submit-order');
        submitButton.disabled = true;
        const requestBody = {
            sourceClient: 'WEB_QR',
            items: [...state.basket.values()].map(({ item, quantity }) => ({
                menuItemId: item.id,
                quantity,
                modifiers: [],
                notes: null
            }))
        };
        try {
            const order = await request(`/api/v1/sessions/${encodeURIComponent(state.session.id)}/orders`, {
                method: 'POST',
                headers: { 'Idempotency-Key': state.pendingIdempotencyKey },
                body: JSON.stringify(requestBody)
            });
            state.basket.clear();
            state.pendingIdempotencyKey = null;
            renderBasket();
            showOrderConfirmation(order);
            setScreen('complete');
        } catch (error) {
            apiError(error);
        } finally {
            submitButton.disabled = basketCount() === 0;
        }
    }

    function createRequestKey() {
        if (window.crypto?.randomUUID) return window.crypto.randomUUID();
        const bytes = new Uint8Array(16);
        window.crypto.getRandomValues(bytes);
        return [...bytes].map(byte => byte.toString(16).padStart(2, '0')).join('');
    }

    function showOrderConfirmation(order) {
        document.getElementById('order-confirmation').textContent = `Order round ${order.roundNumber} has been sent to the restaurant.`;
        const items = document.getElementById('submitted-items');
        items.replaceChildren();
        for (const item of order.items || []) {
            const row = document.createElement('p');
            row.textContent = `${item.quantity} × ${item.itemName}`;
            items.append(row);
        }
        document.getElementById('submitted-total').textContent = `Order total: ${formatMoney(order.total, order.currencyCode || state.currency)}`;
    }

    async function showOrderHistory() {
        if (!state.session) return;
        setScreen('history');
        const container = document.getElementById('order-history');
        container.textContent = 'Loading table orders…';
        try {
            const page = await request(`/api/v1/sessions/${encodeURIComponent(state.session.id)}/orders?page=0&size=20`, { method: 'GET' });
            container.replaceChildren();
            if (!page.content?.length) {
                container.textContent = 'No orders have been placed for this table session yet.';
                return;
            }
            for (const order of page.content) {
                const card = document.createElement('article');
                card.className = 'history-card';
                const heading = document.createElement('h2');
                heading.textContent = `Round ${order.roundNumber} · ${order.status}`;
                const total = document.createElement('p');
                total.textContent = `Total: ${formatMoney(order.total, order.currencyCode || state.currency)}`;
                const lines = document.createElement('p');
                lines.className = 'history-item-list';
                lines.textContent = (order.items || []).map(item => `${item.quantity} × ${item.itemName}`).join(' · ');
                card.append(heading, total, lines);
                container.append(card);
            }
        } catch (error) {
            container.textContent = '';
            apiError(error);
        }
    }

    document.getElementById('start-order').addEventListener('click', () => setScreen('party'));
    document.querySelectorAll('.guest-choice').forEach(button => {
        button.addEventListener('click', () => {
            state.guests = Number(button.dataset.guests);
            document.querySelectorAll('.guest-choice').forEach(choice => choice.classList.toggle('selected', choice === button));
            const description = state.guests === 9 ? '9 or more guests' : `${state.guests} ${state.guests === 1 ? 'guest' : 'guests'}`;
            confirmAction('Confirm party size', `Are you ordering for ${description}?`, startSession);
        });
    });
    document.querySelectorAll('[data-digit]').forEach(button => {
        button.addEventListener('click', () => {
            const input = document.getElementById('item-code');
            if (input.value.length < 20) input.value += button.dataset.digit;
            input.focus({ preventScroll: true });
        });
    });
    document.getElementById('clear-code').addEventListener('click', () => {
        const input = document.getElementById('item-code');
        input.value = input.value.slice(0, -1);
    });
    document.getElementById('find-item').addEventListener('click', findItem);
    document.getElementById('item-code').addEventListener('keydown', event => {
        if (event.key === 'Enter') findItem();
    });
    document.getElementById('quantity-minus').addEventListener('click', () => changeQuantity(-1));
    document.getElementById('quantity-plus').addEventListener('click', () => changeQuantity(1));
    document.getElementById('back-to-code').addEventListener('click', () => setScreen('code'));
    document.getElementById('add-to-basket').addEventListener('click', addSelectedItem);
    document.getElementById('add-more').addEventListener('click', () => setScreen('code'));
    document.getElementById('history-add-more').addEventListener('click', () => setScreen('code'));
    document.getElementById('submit-order').addEventListener('click', () => {
        confirmAction('Send this order?', 'Please check the basket. The order will be sent to the restaurant.', submitOrder, 'Order');
    });
    document.getElementById('order-more').addEventListener('click', () => setScreen('code'));
    document.getElementById('view-history').addEventListener('click', showOrderHistory);
    document.querySelectorAll('.quick-nav [data-view]').forEach(button => {
        button.addEventListener('click', () => {
            if (button.dataset.view === 'history') showOrderHistory();
            else if (button.dataset.view === 'basket') {
                renderBasket();
                setScreen('basket');
            } else if (state.canOrder) setScreen('code');
        });
    });

    renderBasket();
})();