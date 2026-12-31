import {api, el, id, manager, beverageTypes, packagingTypes, money, decimalText, bindPrice, quantity, price, notice, showError,
    clearNotice, loaded, button, busy, emptyRow, stateBadge, consumeFlash, saved, searchEvents, statusAction} from './shop-api.js';

async function list() {
    const rows = document.querySelector('#beverage-rows');
    let generation = 0;
    const dialog = document.querySelector('#details-dialog');
    document.querySelector('#details-close').onclick = () => dialog.close();
    async function details(itemId) {
        try {
            const item = await api('beverages/' + id(itemId));
            const grid = el('dl', {className: 'detail-grid'});
            for (const [label, value] of [['Mã đồ uống', item.code], ['Tên đồ uống', item.name],
                ['Loại đồ uống', beverageTypes[item.type]], ['Thương hiệu', item.brand],
                ['Dung tích', item.volumeMl + ' ml'], ['Quy cách', packagingTypes[item.packaging]],
                ['Giá bán', money(item.price) + ' VND'], ['Trạng thái', item.active ? 'Đang kinh doanh' : 'Ngừng kinh doanh']]) {
                grid.append(el('div', {}, el('dt', {}, label), el('dd', {}, value)));
            }
            const actions = el('div', {className: 'actions'}, el('a', {href: '/inventory?beverageId=' + id(item.itemId)}, 'Xem tồn kho'));
            if (manager) actions.append(el('a', {href: `/beverages/${id(item.itemId)}/edit`, className: 'button'}, 'Sửa đồ uống'));
            document.querySelector('#details-content').replaceChildren(grid, actions);
            document.querySelector('#details-title').textContent = item.name;
            dialog.showModal();
        } catch (error) { showError(error); }
    }
    const changeState = statusAction('beverages', load);
    async function load() {
        const run = ++generation;
        rows.setAttribute('aria-busy', 'true');
        try {
            const items = await api('beverages?q=' + id(document.querySelector('#search').value.trim()));
            if (run !== generation) return;
            rows.replaceChildren(...items.map(item => {
                const actions = el('div', {className: 'row-actions'}, button('Chi tiết', () => details(item.itemId), 'secondary', {'data-details': item.itemId}));
                if (manager) actions.append(el('a', {href: `/beverages/${id(item.itemId)}/edit`, className: 'button secondary'}, 'Sửa'),
                    button(item.active ? 'Ngừng bán' : 'Mở bán lại', () => changeState(item), 'text-button', {'data-status': item.itemId}));
                return el('tr', {'data-item-id': item.itemId},
                    el('td', {}, el('span', {className: 'item-name'}, item.name), el('span', {className: 'item-code'}, item.code)),
                    el('td', {}, beverageTypes[item.type], el('small', {}, item.brand)),
                    el('td', {}, item.volumeMl + ' ml', el('small', {}, packagingTypes[item.packaging])),
                    el('td', {className: 'number'}, money(item.price)), el('td', {}, stateBadge(item.active)), el('td', {}, actions));
            }));
            if (!items.length) rows.append(emptyRow(6, 'Không có đồ uống phù hợp. Hãy thử tên hoặc mã khác.'));
            document.querySelector('#result-count').textContent = `${items.length} đồ uống`;
        } catch (error) { if (run === generation) showError(error); }
        finally { if (run === generation) { rows.removeAttribute('aria-busy'); loaded(); } }
    }
    consumeFlash(); searchEvents(load); await load();
}

async function form() {
    const form = document.querySelector('#beverage-form');
    const editing = document.body.dataset.editing === 'true';
    const itemId = document.body.dataset.itemId;
    if (editing) {
        const item = await api('beverages/' + id(itemId));
        for (const key of ['code', 'name', 'type', 'brand', 'volumeMl', 'packaging', 'price', 'active']) {
            form.elements[key].value = key === 'price' ? decimalText(item[key]) : String(item[key]);
        }
    }
    bindPrice(form.elements.price);
    loaded(); form.hidden = false;
    form.addEventListener('submit', async event => {
        event.preventDefault(); clearNotice();
        if (!form.reportValidity()) return;
        const submit = document.querySelector('#save-beverage');
        await busy(submit, async () => {
            try {
                const fields = Object.fromEntries(new FormData(form));
                fields.volumeMl = quantity(fields.volumeMl);
                fields.price = price(fields.price);
                fields.active = fields.active === 'true';
                await api('beverages' + (editing ? '/' + id(itemId) : ''), {method: editing ? 'PUT' : 'POST', body: fields});
                saved(editing ? 'Đã lưu thay đổi đồ uống.' : 'Đã thêm đồ uống. Tồn kho ban đầu bằng 0.', '/beverages');
            } catch (error) { showError(error); }
        });
    });
}

(document.body.dataset.page === 'beverages' ? list() : form()).catch(error => { loaded(); showError(error); });
