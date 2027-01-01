import {api, el, id, money, dateTime, quantity, notice, showError, clearNotice, loaded, button} from './shop-api.js';

const dialog = document.querySelector('#checkout-dialog');
const confirm = document.querySelector('#confirm-sale');
const close = document.querySelector('#close-review');
const cancel = document.querySelector('#cancel-sale');
const cancelForm = document.querySelector('#cancel-sale-form');
const cancelReason = document.querySelector('#cancel-reason');
cancelReason.addEventListener('input', () => cancelReason.setCustomValidity(''));
const pendingKey = 'shop.pending-sale.' + document.body.dataset.username;
let cart = {lines: [], total: '0'};
let cartHealthy = false;
let offered = [];
let beverages = new Map();
let combos = new Map();
let stock = new Map();
let kind = 'all';
let quote = null;
let cancelling = false;
let pending = null;
let sending = false;
let mutating = false;
let productsGeneration = 0;

const locked = () => sending || mutating || pending !== null;

function controls() {
    document.querySelectorAll('[data-sale-control]').forEach(control => { control.disabled = locked(); });
    document.querySelector('#review-sale').disabled = locked() || !cartHealthy || !cart.lines.length;
    document.querySelector('#repair-cart').disabled = locked();
    confirm.disabled = sending || !quote;
    close.disabled = sending || pending !== null;
    confirm.textContent = pending ? (cancelling ? 'Kiểm tra lại lệnh hủy' : 'Kiểm tra lại giao dịch')
        : (cancelling ? 'Xác nhận hủy đơn' : 'Xác nhận bán hàng');
    cancel.disabled = sending || pending !== null;
    cancel.textContent = cancelling ? 'Trở lại thanh toán' : 'Hủy đơn trước thanh toán';
    cancel.classList.toggle('danger-button', !cancelling);
    cancelForm.hidden = !cancelling;
    cancelReason.disabled = sending || pending !== null;
    document.querySelector('#checkout-title').textContent = cancelling ? 'Xác nhận hủy đơn trước thanh toán' : 'Kiểm tra và xác nhận bán hàng';
    document.querySelector('#checkout-subtitle').textContent = cancelling ? 'Lưu đơn đã hủy vào lịch sử' : 'Thanh toán tiền mặt mô phỏng';
    document.querySelector('#quote-total-label').textContent = cancelling ? 'Giá trị đơn hủy' : 'Tổng cần thanh toán';
    document.querySelector('#checkout-payment-note').hidden = cancelling;
    confirm.setAttribute('aria-busy', String(sending));
}

function components(parts) {
    return parts?.length ? el('ul', {className: 'component-list'}, parts.map(part =>
        el('li', {}, `${part.unitsPerCombo} × ${part.name} (${part.code}) / combo`))) : null;
}

function renderProducts() {
    const items = offered.filter(item => kind === 'all' || (item.components.length ? 'combo' : 'beverage') === kind);
    const container = document.querySelector('#sale-items');
    container.replaceChildren(...items.map(item => {
        const combo = combos.get(item.itemId);
        const drink = beverages.get(item.itemId);
        const amount = el('input', {id: 'add-quantity-' + item.itemId, type: 'number', min: 1, max: 2147483647, step: 1, value: 1, required: true, 'data-sale-control': true});
        const add = el('form', {className: 'add-item', onsubmit: event => {
            event.preventDefault();
            if (!add.reportValidity()) return;
            mutate(async () => api('cart/items', {method: 'POST', body: {itemId: item.itemId, quantity: quantity(amount.value)}}), 'Đã thêm mặt hàng vào giỏ.');
        }}, el('div', {}, el('label', {for: amount.id}, 'Số lượng'), amount),
            el('button', {type: 'submit', 'data-add-id': item.itemId, 'data-sale-control': true}, 'Thêm vào giỏ'));
        return el('article', {className: 'product-tile', 'data-product-id': item.itemId},
            el('span', {className: 'item-code'}, combo?.code || drink?.code || 'Combo đồ uống'),
            el('h3', {}, item.productName), el('p', {className: 'product-price'}, money(item.unitPrice) + ' VND'),
            components(item.components), el('p', {className: 'product-meta'}, combo
                ? 'Tồn kho theo từng đồ uống thành phần'
                : `Hiện có: ${stock.get(item.itemId)?.quantity ?? '—'} đơn vị${drink ? ' · ' + drink.volumeMl + ' ml' : ''}`), add);
    }));
    if (!items.length) container.append(el('div', {className: 'panel empty-state'}, 'Không có mặt hàng đang bán phù hợp. Hãy thử tên hoặc mã khác.'));
    document.querySelector('#sale-item-count').textContent = `${items.length} mặt hàng đang kinh doanh`;
    controls();
}

function renderCart() {
    const lines = document.querySelector('#cart-lines');
    if (!cartHealthy) {
        lines.replaceChildren(el('li', {className: 'empty-state'}, 'Giỏ hàng cần được cập nhật trước khi thanh toán.'));
        document.querySelector('#cart-total').textContent = '—';
        document.querySelector('#cart-count').textContent = '';
        controls(); return;
    }
    lines.replaceChildren(...cart.lines.map(line => {
        const input = el('input', {id: 'cart-quantity-' + line.itemId, type: 'number', min: 1, max: 2147483647, step: 1, value: line.quantity, required: true, 'data-sale-control': true});
        const update = el('form', {className: 'quantity-actions', onsubmit: event => {
            event.preventDefault();
            if (!update.reportValidity()) return;
            mutate(async () => api('cart/items/' + id(line.itemId), {method: 'PUT', body: {quantity: quantity(input.value)}}));
        }}, el('div', {}, el('label', {for: input.id}, 'Số lượng'), input),
            el('button', {type: 'submit', className: 'secondary', 'data-sale-control': true}, 'Cập nhật'),
            button('Bỏ món', () => mutate(() => api('cart/items/' + id(line.itemId), {method: 'DELETE'})), 'text-button danger-button', {'data-remove-id': line.itemId, 'data-sale-control': true}));
        return el('li', {className: 'cart-line', 'data-cart-id': line.itemId}, el('h3', {}, line.productName),
            el('p', {className: 'line-price'}, 'Đơn giá: ' + money(line.unitPrice) + ' VND'), components(line.components), update,
            el('p', {className: 'line-total'}, money(line.lineTotal) + ' VND'));
    }));
    if (!cart.lines.length) lines.append(el('li', {className: 'empty-state'}, el('p', {}, 'Giỏ hàng đang trống.'), el('p', {}, 'Chọn đồ uống hoặc combo để bắt đầu.')));
    document.querySelector('#cart-total').textContent = money(cart.total) + ' VND';
    document.querySelector('#cart-count').textContent = cart.lines.length + ' dòng hàng';
    controls();
}

async function loadProducts() {
    const run = ++productsGeneration;
    try {
        const [items, drinks, sets, quantities] = await Promise.all([
            api('sale-items?q=' + id(document.querySelector('#sale-search').value.trim())), api('beverages'), api('combos'), api('inventory')
        ]);
        if (run !== productsGeneration) return;
        offered = items; beverages = new Map(drinks.map(item => [item.itemId, item]));
        combos = new Map(sets.map(item => [item.itemId, item])); stock = new Map(quantities.map(item => [item.beverageId, item]));
        renderProducts();
    } catch (error) {
        if (run === productsGeneration) {
            // Do not leave stale offered items selectable when refresh fails.
            offered = []; renderProducts(); showError(error);
        }
    } finally { if (run === productsGeneration) loaded(); }
}

async function loadCart() {
    try {
        cart = await api('cart'); cartHealthy = true;
        clearNotice(document.querySelector('#cart-notice'));
        document.querySelector('#repair-cart').hidden = true;
    } catch (error) {
        cartHealthy = false;
        showError(error, document.querySelector('#cart-notice'));
        document.querySelector('#repair-cart').hidden = error.code !== 'PRODUCT_INACTIVE';
    }
    renderCart();
}

async function mutate(operation, success) {
    if (locked()) return;
    mutating = true; controls(); clearNotice();
    try {
        cart = await operation(); cartHealthy = true; quote = null;
        clearNotice(document.querySelector('#cart-notice'));
        document.querySelector('#repair-cart').hidden = true;
        if (success) notice(success, 'success');
        renderCart();
    } catch (error) { showError(error); await loadCart(); }
    finally { mutating = false; controls(); }
}

function renderQuote() {
    document.querySelector('#quote-lines').replaceChildren(...quote.lines.map(line => el('tr', {},
        el('td', {}, el('strong', {}, line.productName), components(line.components)),
        el('td', {className: 'number'}, money(line.unitPrice)), el('td', {className: 'number'}, line.quantity),
        el('td', {className: 'number'}, money(line.lineTotal)))));
    document.querySelector('#quote-total').textContent = money(quote.total) + ' VND';
    document.querySelector('#quote-expiry').textContent = 'Báo giá có hiệu lực đến ' + dateTime(quote.expiresAt) + '.';
    controls();
}

function forgetPending() {
    pending = null;
    try { sessionStorage.removeItem(pendingKey); } catch { /* A remaining key will safely replay the same order. */ }
}

document.querySelector('#review-sale').onclick = async () => {
    if (locked() || !cartHealthy || !cart.lines.length) return;
    mutating = true; controls(); clearNotice(); clearNotice(document.querySelector('#checkout-notice'));
    try {
        quote = await api('checkout/review', {method: 'POST'});
        cancelling = false; cancelReason.value = '';
        renderQuote(); dialog.showModal();
    } catch (error) { showError(error); await loadCart(); }
    finally { mutating = false; controls(); }
};

close.onclick = () => { if (!pending && !sending) { dialog.close(); quote = null; controls(); } };
dialog.addEventListener('cancel', event => {
    if (pending || sending) event.preventDefault();
    else { quote = null; controls(); }
});

cancel.onclick = () => {
    if (pending || sending) return;
    cancelling = !cancelling; controls();
    if (cancelling) cancelReason.focus();
};

confirm.onclick = async () => {
    if (sending || !quote) return;
    if (cancelling && !pending) {
        cancelReason.setCustomValidity(cancelReason.value.trim() ? '' : 'Vui lòng nhập lý do hủy.');
        if (!cancelForm.reportValidity()) return;
    }
    const action = pending?.action || (cancelling ? 'cancel' : 'confirm');
    const attempt = pending || {...quote, action, reason: cancelling ? cancelReason.value.trim() : undefined};
    // Persist BEFORE sending, so a lost reply or reload retries these exact identifiers.
    try { sessionStorage.setItem(pendingKey, JSON.stringify(attempt)); }
    catch { notice('Trình duyệt chưa lưu được trạng thái giao dịch. Hãy cho phép lưu trữ của trang rồi xác nhận lại.', 'error', document.querySelector('#checkout-notice')); return; }
    pending = attempt; sending = true; controls(); clearNotice(document.querySelector('#checkout-notice'));
    try {
        const result = await api('checkout/' + action, {method: 'POST', body: {
            requestKey: pending.requestKey, quoteVersion: pending.quoteVersion, ...(action === 'cancel' ? {reason: pending.reason} : {})}});
        if (result.status !== (action === 'cancel' ? 'CANCELED' : 'COMPLETED')) throw new Error('Trạng thái trả về chưa đúng với thao tác. Hãy kiểm tra lại kết quả.');
        forgetPending(); quote = null; dialog.close();
        document.querySelector('#sale-result-title').textContent = action === 'cancel' ? 'Đơn hàng đã hủy' : 'Bán hàng thành công';
        document.querySelector('#sale-result-message').textContent = action === 'cancel'
            ? 'Đơn đã được lưu ở trạng thái Đã hủy. Tồn kho giữ nguyên, không ghi nhận doanh thu.' : result.replayed
            ? 'Đã tìm thấy đơn được ghi nhận trước đó. Giao dịch không bị ghi nhận lần hai.'
            : 'Đơn đã hoàn tất. Tồn kho và lịch sử bán hàng đã được cập nhật.';
        document.querySelector('#sale-result-total').textContent = money(result.total) + ' VND';
        document.querySelector('#sale-order-link').href = '/orders/' + id(result.orderId);
        const receipt = document.querySelector('#sale-result'); receipt.hidden = false;
        clearNotice(); await Promise.all([loadCart(), loadProducts()]); receipt.scrollIntoView({block: 'start'});
    } catch (error) {
        if ((error.code === 'QUOTE_CHANGED' || error.code === 'QUOTE_EXPIRED') && error.body.quote) {
            forgetPending(); quote = error.body.quote;
            cart = {lines: quote.lines, total: quote.total}; cartHealthy = true; renderCart(); renderQuote();
            notice(error.message + ' Hãy kiểm tra nội dung bên dưới rồi bấm xác nhận một lần nữa.', 'error', document.querySelector('#checkout-notice'), true);
        } else if (error.status === 0 || error.status >= 500 || error.status === 401 || error.status === 403 || error.code === 'CONCURRENT_UPDATE' || !error.code) {
            // The sale may have committed. Never make a new review or allow a new cart until resolved.
            notice('Chưa xác minh được kết quả. Bấm nút kiểm tra lại để nhận đúng kết quả, tránh ghi nhận hai lần. ' + error.message,
                'error', document.querySelector('#checkout-notice'), true);
            if (error.status === 401 || error.status === 403) document.querySelector('#checkout-notice').append(el('p', {}, el('a', {href: '/login'}, 'Đăng nhập lại')));
        } else {
            forgetPending(); showError(error, document.querySelector('#checkout-notice'));
            await loadCart();
        }
    } finally { sending = false; controls(); }
};

document.querySelector('#repair-cart').onclick = async () => {
    if (locked()) return;
    mutating = true; controls();
    try {
        const [drinks, sets] = await Promise.all([api('beverages'), api('combos')]);
        const unavailable = [...drinks.filter(item => !item.active), ...sets.filter(item => !item.available)];
        for (const item of unavailable) {
            try { await api('cart/items/' + id(item.itemId), {method: 'DELETE'}); }
            catch (error) {
                // Other inactive lines can still prevent the response summary after one line is removed.
                if (error.code !== 'PRODUCT_INACTIVE' && error.code !== 'CART_ITEM_NOT_FOUND') throw error;
            }
        }
        quote = null; await loadCart(); await loadProducts();
        if (cartHealthy) notice('Đã bỏ mặt hàng ngừng bán khỏi giỏ. Các mặt hàng khác vẫn được giữ lại.', 'success');
    } catch (error) { showError(error); await loadCart(); }
    finally { mutating = false; controls(); }
};

document.querySelector('#sale-search').value = new URLSearchParams(location.search).get('q') || '';
document.querySelector('#sale-search-form').onsubmit = event => {
    event.preventDefault(); if (locked()) return;
    const url = new URL(location.href); const query = document.querySelector('#sale-search').value.trim();
    query ? url.searchParams.set('q', query) : url.searchParams.delete('q'); history.replaceState(null, '', url);
    loadProducts();
};
document.querySelectorAll('[data-kind]').forEach(control => { control.onclick = () => {
    kind = control.dataset.kind;
    document.querySelectorAll('[data-kind]').forEach(item => item.setAttribute('aria-pressed', String(item === control)));
    renderProducts();
}; });
document.querySelector('#refresh-sales').onclick = () => { if (!locked()) { clearNotice(); Promise.all([loadProducts(), loadCart()]); } };
document.querySelector('#next-sale').onclick = () => {
    document.querySelector('#sale-result').hidden = true; document.querySelector('#sale-search').focus();
};

try {
    const stored = JSON.parse(sessionStorage.getItem(pendingKey));
    const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (stored && uuid.test(stored.requestKey) && uuid.test(stored.quoteVersion) && Array.isArray(stored.lines) && stored.expiresAt) {
        if (stored.action && !['confirm', 'cancel'].includes(stored.action)) throw new Error('Thao tác không hợp lệ');
        if (stored.action === 'cancel' && (typeof stored.reason !== 'string' || !stored.reason.trim() || stored.reason.length > 255)) throw new Error('Thiếu lý do hủy');
        cancelling = stored.action === 'cancel'; cancelReason.value = stored.reason || '';
        pending = stored; quote = stored; renderQuote(); dialog.showModal();
        notice('Có một giao dịch chưa xác minh kết quả. Hãy kiểm tra lại giao dịch đó trước khi bán tiếp.', 'error', document.querySelector('#checkout-notice'));
    }
} catch { /* No previous confirmation is recovered when storage is unavailable or malformed. */ }

await Promise.all([loadProducts(), loadCart()]);
controls();
