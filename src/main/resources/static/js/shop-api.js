const moneyFields = new Set(['price', 'unitPrice', 'lineTotal', 'total']);
let csrfPromise;

export class ApiError extends Error {
    constructor(message, status = 0, body = {}) {
        super(message);
        this.status = status;
        this.body = body;
        this.code = body.code;
    }
}

async function readJson(response) {
    if (response.redirected && new URL(response.url).pathname === '/login') {
        throw new ApiError('Phiên đăng nhập đã kết thúc. Vui lòng đăng nhập lại.', 401, {code: 'LOGIN_REQUIRED'});
    }
    if (!response.headers.get('content-type')?.includes('application/json')) {
        throw new ApiError(response.status === 403
            ? 'Bạn không có quyền thực hiện thao tác này hoặc phiên làm việc đã thay đổi. Hãy đăng nhập lại.'
            : 'Chưa đọc được kết quả từ cửa hàng. Vui lòng thử lại.', response.status);
    }
    // Preserve the server's decimal tokens instead of rounding money through a JS double.
    return JSON.parse(await response.text(), (key, value, context) => {
        if (!moneyFields.has(key) || typeof value !== 'number') return value;
        if (context?.source) return context.source;
        if (Math.abs(value) > Number.MAX_SAFE_INTEGER / 100) {
            throw new ApiError('Trình duyệt chưa hỗ trợ đọc chính xác số tiền lớn này. Vui lòng dùng Chrome phiên bản mới.', 0, {code: 'UNREADABLE_RESPONSE'});
        }
        return String(value);
    });
}

export async function api(path, {method = 'GET', body} = {}) {
    const headers = {Accept: 'application/json'};
    if (method !== 'GET') {
        csrfPromise ??= fetch('/api/csrf', {credentials: 'same-origin', headers: {Accept: 'application/json'}})
            .then(async response => {
                const token = await readJson(response);
                if (!response.ok || !token.headerName || !token.token) throw new ApiError('Không lấy được mã bảo vệ phiên. Vui lòng đăng nhập lại.', 403);
                return token;
            }).catch(error => { csrfPromise = undefined; throw error; });
        const csrf = await csrfPromise;
        headers[csrf.headerName] = csrf.token;
    }
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    let response;
    try {
        response = await fetch('/api/' + path, {
            method, credentials: 'same-origin', headers,
            ...(body === undefined ? {} : {body: JSON.stringify(body)})
        });
    } catch (cause) {
        throw new ApiError('Chưa nhận được phản hồi. Kiểm tra kết nối rồi thử lại.', 0, {code: 'CONNECTION_LOST'});
    }
    let result;
    try { result = await readJson(response); }
    catch (error) {
        if (error instanceof ApiError) throw error;
        throw new ApiError('Chưa đọc được kết quả giao dịch. Vui lòng kiểm tra lại.', 0, {code: 'UNREADABLE_RESPONSE'});
    }
    if (!response.ok) throw new ApiError(result.message || 'Không thể thực hiện thao tác này.', response.status, result);
    return result;
}

export function el(tag, attributes = {}, ...children) {
    const node = document.createElement(tag);
    for (const [name, value] of Object.entries(attributes)) {
        if (value === null || value === undefined || value === false) continue;
        if (name.startsWith('on') && typeof value === 'function') node.addEventListener(name.slice(2), value);
        else if (name === 'className') node.className = value;
        else if (name === 'value') node.value = value;
        else node.setAttribute(name, value === true ? '' : String(value));
    }
    for (const child of children.flat(Infinity)) {
        if (child !== null && child !== undefined && child !== false) node.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
    return node;
}

export const id = value => encodeURIComponent(value);
export const manager = document.body.dataset.manager === 'true';
export const beverageTypes = {SOFT_DRINK: 'Nước giải khát', WATER: 'Nước uống đóng chai', JUICE: 'Nước trái cây', TEA: 'Trà', COFFEE: 'Cà phê', MILK: 'Sữa', OTHER: 'Khác'};
export const packagingTypes = {CAN: 'Lon', BOTTLE: 'Chai', CARTON: 'Hộp', CUP: 'Ly', OTHER: 'Khác'};

export function decimalText(value) {
    const match = String(value ?? '0').match(/^(-?)(\d+)(?:\.(\d*))?(?:[eE]([+-]?\d+))?$/);
    if (!match) return '';
    const digits = match[2] + (match[3] || '');
    const point = match[2].length + Number(match[4] || 0);
    const whole = (point <= 0 ? '0' : digits.slice(0, point).padEnd(point, '0')).replace(/^0+(?=\d)/, '');
    const fraction = point < 0 ? '0'.repeat(-point) + digits : digits.slice(point);
    return match[1] + whole + (fraction ? '.' + fraction : '');
}

export function money(value) {
    const decimal = decimalText(value);
    if (!decimal) return '—';
    const [whole, fraction = ''] = decimal.split('.');
    return whole.replace(/\B(?=(\d{3})+(?!\d))/g, '.') + ',' + fraction.padEnd(2, '0').slice(0, 2);
}

export function dateTime(value) {
    const date = new Date(value);
    return value && !Number.isNaN(date.getTime()) ? new Intl.DateTimeFormat('vi-VN', {dateStyle: 'short', timeStyle: 'medium'}).format(date) : '—';
}

export function quantity(value) {
    const number = Number(value);
    if (!Number.isInteger(number) || number < 1 || number > 2147483647) throw new Error('Số lượng phải là số nguyên từ 1 đến 2.147.483.647.');
    return number;
}

// Keep the amount as text throughout, including prices beyond Number.MAX_SAFE_INTEGER.
function groupPrice(text) {
    const [whole, fraction] = text.split(',');
    return whole.replace(/\B(?=(\d{3})+(?!\d))/g, '.') + (fraction === undefined ? '' : ',' + fraction);
}

export function bindPrice(input) {
    input.value = groupPrice(input.value.replace('.', ','));
    input.addEventListener('beforeinput', event => {
        const pos = input.selectionStart;
        if (pos !== input.selectionEnd) return;
        // Skip a grouping mark when deleting the adjacent digit.
        if (event.inputType === 'deleteContentBackward' && input.value[pos - 1] === '.') {
            input.setSelectionRange(pos - 2, pos);
        } else if (event.inputType === 'deleteContentForward' && input.value[pos] === '.') {
            input.setSelectionRange(pos, pos + 2);
        }
    });
    input.addEventListener('input', event => {
        if (event.isComposing) return;
        let text = input.value;
        const pos = input.selectionStart;
        // Accept a decimal key or a pasted API decimal as well as Vietnamese notation.
        if (event.inputType === 'insertText' && event.data === '.') {
            text = text.slice(0, pos - 1) + ',' + text.slice(pos);
        } else if (/^\d+\.\d{1,2}$/.test(text) && !event.inputType?.startsWith('delete')) {
            text = text.replace('.', ',');
        }
        const raw = text.replaceAll('.', '');
        if (!/^\d{0,17}(,\d{0,2})?$/.test(raw)) {
            input.setCustomValidity('Chỉ nhập tối đa 17 chữ số phần nguyên và 2 chữ số thập phân.');
            return;
        }
        input.setCustomValidity('');
        const formatted = groupPrice(raw);
        const right = text.slice(pos).replaceAll('.', '').length;
        input.value = formatted;
        let caret = formatted.length;
        for (let n = 0; n < right && caret > 0;) {
            if (formatted[--caret] !== '.') n++;
        }
        input.setSelectionRange(caret, caret);
    });
}

export function price(value) {
    const decimal = value.trim().replaceAll('.', '').replace(',', '.');
    if (!/^\d{1,17}(\.\d{1,2})?$/.test(decimal) || !/[1-9]/.test(decimal)) {
        throw new Error('Giá bán phải lớn hơn 0, tối đa 17 chữ số phần nguyên và 2 chữ số thập phân.');
    }
    // Jackson binds a decimal string to BigDecimal without a binary floating-point conversion.
    return decimal;
}

export function notice(message, kind = 'error', target = document.querySelector('#page-notice'), focus = false) {
    if (!target) return;
    target.className = 'notice-slot alert ' + kind;
    target.setAttribute('role', kind === 'error' ? 'alert' : 'status');
    target.replaceChildren(el('p', {}, message));
    target.hidden = false;
    if (focus) target.focus();
}

export function showError(error, target = document.querySelector('#page-notice')) {
    notice(error.message || 'Có lỗi xảy ra. Vui lòng thử lại.', 'error', target, true);
    if (error.status === 401 || error.status === 403) {
        target?.append(el('p', {}, el('a', {href: '/login'}, 'Đăng nhập lại')));
    }
}

export function clearNotice(target = document.querySelector('#page-notice')) {
    if (target) { target.hidden = true; target.replaceChildren(); }
}

export function loaded() { document.querySelector('#page-loading')?.setAttribute('hidden', ''); }
export const button = (label, handler, className = 'secondary', attributes = {}) =>
    el('button', {type: 'button', className, ...attributes, onclick: handler}, label);

export async function busy(control, operation) {
    if (control.disabled) return;
    control.disabled = true;
    control.setAttribute('aria-busy', 'true');
    try { return await operation(); }
    finally { control.disabled = false; control.removeAttribute('aria-busy'); }
}

export function emptyRow(columns, text) {
    return el('tr', {}, el('td', {colspan: columns, className: 'empty-state'}, text));
}

export function stateBadge(active, available = active) {
    return el('span', {className: 'badge ' + (active && available ? 'active' : 'locked')},
        !active ? 'Ngừng kinh doanh' : available ? 'Đang kinh doanh' : 'Thành phần ngừng bán');
}

export function consumeFlash() {
    try {
        const message = sessionStorage.getItem('shop.flash');
        sessionStorage.removeItem('shop.flash');
        if (message) notice(message, 'success');
    } catch { /* Navigation still works if browser storage is disabled. */ }
}

export function saved(message, location) {
    try { sessionStorage.setItem('shop.flash', message); } catch { /* Optional UI feedback. */ }
    window.location.assign(location);
}

export function searchEvents(load) {
    const field = document.querySelector('#search');
    field.value = new URLSearchParams(location.search).get('q') || '';
    document.querySelector('#search-form').addEventListener('submit', event => {
        event.preventDefault();
        const url = new URL(location.href);
        field.value.trim() ? url.searchParams.set('q', field.value.trim()) : url.searchParams.delete('q');
        history.replaceState(null, '', url);
        clearNotice();
        load();
    });
    document.querySelector('#reload').addEventListener('click', () => { clearNotice(); load(); });
}

export function statusAction(resource, reload) {
    const dialog = document.querySelector('#status-dialog');
    const confirm = document.querySelector('#status-confirm');
    const cancel = document.querySelector('#status-cancel');
    let selected;
    cancel.onclick = () => dialog.close();
    dialog.addEventListener('cancel', event => { if (confirm.disabled) event.preventDefault(); });
    confirm.onclick = async () => {
        cancel.disabled = true;
        await busy(confirm, async () => {
            try {
                await api(`${resource}/${id(selected.itemId)}/active`, {method: 'PATCH', body: {active: !selected.active}});
                dialog.close();
                notice('Đã cập nhật trạng thái kinh doanh.', 'success');
                await reload();
            } catch (error) { showError(error, document.querySelector('#status-notice')); }
        });
        cancel.disabled = false;
    };
    return item => {
        selected = item;
        clearNotice(document.querySelector('#status-notice'));
        document.querySelector('#status-title').textContent = item.active ? 'Ngừng kinh doanh?' : 'Mở lại kinh doanh?';
        document.querySelector('#status-description').textContent = item.active
            ? `Ngừng kinh doanh “${item.name}” sẽ không xóa dữ liệu đơn cũ.${resource === 'beverages' ? ' Các combo chứa đồ uống này cũng không thể bán.' : ''}`
            : `Cho phép bán lại “${item.name}” với giá và thành phần hiện có.`;
        confirm.textContent = item.active ? 'Ngừng kinh doanh' : 'Mở lại kinh doanh';
        dialog.showModal();
    };
}
