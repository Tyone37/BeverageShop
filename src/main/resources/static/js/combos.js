import {api, el, id, manager, money, decimalText, bindPrice, quantity, price, notice, showError, clearNotice, loaded, button, busy,
    emptyRow, stateBadge, consumeFlash, saved, searchEvents, statusAction} from './shop-api.js';

async function list() {
    const rows = document.querySelector('#combo-rows');
    let generation = 0;
    const changeState = statusAction('combos', load);
    async function load() {
        const run = ++generation;
        rows.setAttribute('aria-busy', 'true');
        try {
            const items = await api('combos?q=' + id(document.querySelector('#search').value.trim()));
            if (run !== generation) return;
            rows.replaceChildren(...items.map(item => {
                const actions = el('div', {className: 'row-actions'});
                if (manager) actions.append(el('a', {href: `/combos/${id(item.itemId)}/edit`, className: 'button secondary'}, 'Sửa'),
                    button(item.active ? 'Ngừng bán' : 'Mở bán lại', () => changeState(item), 'text-button', {'data-status': item.itemId}));
                else actions.append(el('a', {href: '/sales?q=' + id(item.code || item.name)}, 'Đến quầy bán hàng'));
                return el('tr', {'data-item-id': item.itemId},
                    el('td', {}, el('span', {className: 'item-name'}, item.name), el('span', {className: 'item-code'}, item.code || 'Chưa có mã tra cứu')),
                    el('td', {}, el('ul', {className: 'component-list'}, item.items.map(part => el('li', {},
                        `${part.units} × ${part.name} (${part.code})${part.active ? '' : ' — Đã ngừng bán'}`)))),
                    el('td', {className: 'number'}, money(item.price)), el('td', {}, stateBadge(item.active, item.available)), el('td', {}, actions));
            }));
            if (!items.length) rows.append(emptyRow(5, 'Không có combo phù hợp. Hãy thử tên hoặc mã khác.'));
            document.querySelector('#result-count').textContent = `${items.length} combo`;
        } catch (error) { if (run === generation) showError(error); }
        finally { if (run === generation) { rows.removeAttribute('aria-busy'); loaded(); } }
    }
    consumeFlash(); searchEvents(load); await load();
}

async function form() {
    const form = document.querySelector('#combo-form');
    const editing = document.body.dataset.editing === 'true';
    const itemId = document.body.dataset.itemId;
    const beverages = await api('beverages');
    const available = beverages.filter(item => item.active);
    const container = document.querySelector('#component-rows');
    let sequence = 0;
    function summarize() {
        const numbers = [...container.querySelectorAll('[name="units"]')].map(input => Number(input.value));
        document.querySelector('#component-summary').textContent = `Tổng định lượng: ${numbers.reduce((sum, amount) => sum + (Number.isInteger(amount) && amount > 0 ? amount : 0), 0)} đơn vị / combo (tối thiểu 2).`;
    }
    function addRow(component) {
        const key = ++sequence;
        const selected = new Set([...container.querySelectorAll('[name="beverageId"]')].map(input => input.value));
        const chosen = component?.beverageId || available.find(item => !selected.has(item.itemId))?.itemId || '';
        const options = [...available];
        const previous = beverages.find(item => item.itemId === chosen);
        if (previous && !previous.active) options.unshift(previous);
        const select = el('select', {id: 'component-' + key, name: 'beverageId', required: true},
            el('option', {value: ''}, 'Chọn đồ uống'), options.map(item => el('option', {value: item.itemId},
                `${item.name} · ${item.code}${item.active ? '' : ' (đã ngừng bán)'}`)));
        select.value = chosen;
        const units = el('input', {id: 'units-' + key, name: 'units', type: 'number', min: 1, max: 2147483647, step: 1, value: component?.units || 1, required: true, oninput: summarize});
        const row = el('div', {className: 'component-row'}, el('div', {}, el('label', {for: select.id}, 'Đồ uống'), select),
            el('div', {}, el('label', {for: units.id}, 'Số đơn vị'), units));
        row.append(button('Bỏ thành phần', () => { row.remove(); summarize(); }, 'text-button danger-button'));
        container.append(row); summarize();
    }
    document.querySelector('#add-component').onclick = () => addRow();
    document.querySelector('#no-beverages').hidden = available.length > 0;
    document.querySelector('#add-component').disabled = available.length === 0;
    document.querySelector('#save-combo').disabled = available.length === 0;
    if (editing) {
        const item = await api('combos/' + id(itemId));
        for (const key of ['code', 'name', 'price', 'active']) {
            form.elements[key].value = key === 'price' ? decimalText(item[key]) : item[key] === null ? '' : String(item[key]);
        }
        item.items.forEach(addRow);
        if (item.items.some(part => !part.active)) notice('Combo có thành phần đã ngừng bán. Hãy bỏ hoặc thay thành phần đó trước khi lưu.');
    } else addRow();
    bindPrice(form.elements.price);
    loaded(); form.hidden = false;
    form.addEventListener('submit', async event => {
        event.preventDefault(); clearNotice();
        if (!form.reportValidity()) return;
        await busy(document.querySelector('#save-combo'), async () => {
            try {
                const fields = Object.fromEntries(new FormData(form));
                fields.code = fields.code.trim() || null;
                fields.price = price(fields.price); fields.active = fields.active === 'true';
                fields.items = [...container.querySelectorAll('.component-row')].map(row => ({
                    beverageId: row.querySelector('[name="beverageId"]').value,
                    units: quantity(row.querySelector('[name="units"]').value)
                }));
                if (!fields.items.length || fields.items.reduce((sum, part) => sum + part.units, 0) < 2) throw new Error('Combo cần ít nhất hai đơn vị đồ uống.');
                if (new Set(fields.items.map(part => part.beverageId)).size !== fields.items.length) throw new Error('Mỗi đồ uống chỉ chọn một lần. Hãy gộp số lượng vào cùng một dòng.');
                if (fields.items.some(part => !available.some(item => item.itemId === part.beverageId))) throw new Error('Hãy thay hoặc bỏ đồ uống đã ngừng kinh doanh.');
                delete fields.beverageId; delete fields.units;
                await api('combos' + (editing ? '/' + id(itemId) : ''), {method: editing ? 'PUT' : 'POST', body: fields});
                saved(editing ? 'Đã lưu thay đổi combo.' : 'Đã thêm combo đồ uống.', '/combos');
            } catch (error) { showError(error); }
        });
    });
}

(document.body.dataset.page === 'combos' ? list() : form()).catch(error => { loaded(); showError(error); });
