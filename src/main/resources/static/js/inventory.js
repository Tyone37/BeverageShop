import {api, el, id, manager, packagingTypes, quantity, dateTime, notice, showError, clearNotice, loaded,
    button, busy, emptyRow, stateBadge, searchEvents} from './shop-api.js';

const rows = document.querySelector('#stock-rows');
let beverages = new Map();
let stock = [];
let selected;
let page = 0;
let historyGeneration = 0;
let stockGeneration = 0;
const size = 20;

function render() {
    const query = document.querySelector('#search').value.trim().toLocaleLowerCase('vi');
    const visible = stock.filter(item => (item.code + ' ' + item.name).toLocaleLowerCase('vi').includes(query));
    rows.replaceChildren(...visible.map(item => {
        const info = beverages.get(item.beverageId);
        const row = el('tr', {'data-item-id': item.beverageId},
            el('td', {}, el('span', {className: 'item-name'}, item.name), el('span', {className: 'item-code'}, item.code)),
            el('td', {}, info ? `${info.volumeMl} ml · ${packagingTypes[info.packaging]}` : '—'),
            el('td', {}, info ? stateBadge(info.active) : '—'),
            el('td', {className: 'number', 'data-stock': item.beverageId}, item.quantity));
        if (manager) row.append(el('td', {}, el('div', {className: 'row-actions'},
            button('Nhập hàng', () => receive(item), 'secondary', {'data-receive': item.beverageId}),
            button('Phiếu nhập', () => selectHistory(item), 'text-button', {'data-history': item.beverageId}))));
        return row;
    }));
    if (!visible.length) rows.append(emptyRow(manager ? 5 : 4, 'Không có đồ uống phù hợp trong kho.'));
    document.querySelector('#result-count').textContent = `${visible.length} mã đồ uống`;
}

async function load() {
    const run = ++stockGeneration;
    rows.setAttribute('aria-busy', 'true');
    try {
        const [items, details] = await Promise.all([api('inventory'), api('beverages')]);
        if (run !== stockGeneration) return;
        stock = items; beverages = new Map(details.map(item => [item.itemId, item])); render();
    } catch (error) { if (run === stockGeneration) showError(error); }
    finally { if (run === stockGeneration) { rows.removeAttribute('aria-busy'); loaded(); } }
}

async function history() {
    if (!selected || !manager) return;
    const run = ++historyGeneration;
    const historyRows = document.querySelector('#receipt-rows');
    const previous = document.querySelector('#history-prev');
    const next = document.querySelector('#history-next');
    clearNotice(document.querySelector('#history-notice'));
    previous.disabled = true; next.disabled = true;
    document.querySelector('#history-panel').hidden = false;
    historyRows.setAttribute('aria-busy', 'true');
    historyRows.replaceChildren(emptyRow(5, 'Đang tải phiếu nhập…'));
    document.querySelector('#history-selection').textContent = `${selected.name} · ${selected.code}`;
    try {
        const receipts = await api(`inventory/receipts?beverageId=${id(selected.beverageId)}&page=${page}&size=${size}`);
        if (run !== historyGeneration) return;
        historyRows.replaceChildren(...receipts.map(receipt => el('tr', {}, el('td', {}, receipt.receiptId),
            el('td', {}, dateTime(receipt.receivedAt)), el('td', {}, receipt.code), el('td', {className: 'number'}, receipt.quantity),
            el('td', {}, receipt.managerId === document.body.dataset.userId ? document.body.dataset.username + ' (bạn)' : receipt.managerId))));
        if (!receipts.length) historyRows.append(emptyRow(5, 'Chưa có phiếu nhập trong trang này.'));
        document.querySelector('#history-page').textContent = `Trang ${page + 1}`;
        previous.disabled = page === 0; next.disabled = receipts.length < size;
    } catch (error) {
        if (run === historyGeneration) {
            historyRows.replaceChildren(emptyRow(5, 'Chưa tải được lịch sử phiếu nhập.'));
            showError(error, document.querySelector('#history-notice'));
            previous.disabled = page === 0;
        }
    } finally { if (run === historyGeneration) historyRows.removeAttribute('aria-busy'); }
}

function selectHistory(item) {
    selected = item; page = 0;
    const url = new URL(location.href); url.searchParams.set('beverageId', item.beverageId); window.history.replaceState(null, '', url);
    history(); document.querySelector('#receipt-history').scrollIntoView({block: 'start'});
}

let receiving;
function receive(item) {
    receiving = item;
    document.querySelector('#receive-form').reset();
    clearNotice(document.querySelector('#receive-notice'));
    document.querySelector('#receive-name').textContent = item.name + ' · ' + item.code;
    document.querySelector('#receive-stock').textContent = item.quantity;
    document.querySelector('#receive-dialog').showModal();
}

if (manager) {
    const dialog = document.querySelector('#receive-dialog');
    const submit = document.querySelector('#receive-submit');
    const cancel = document.querySelector('#receive-cancel');
    cancel.onclick = () => dialog.close();
    dialog.addEventListener('cancel', event => { if (submit.disabled) event.preventDefault(); });
    document.querySelector('#receive-form').addEventListener('submit', async event => {
        event.preventDefault();
        if (!event.target.reportValidity()) return;
        cancel.disabled = true;
        await busy(submit, async () => {
            try {
                const receipt = await api('inventory/receipts', {method: 'POST', body: {beverageId: receiving.beverageId, quantity: quantity(document.querySelector('#receive-quantity').value)}});
                dialog.close(); notice(`Đã lưu phiếu nhập #${receipt.receiptId}: thêm ${receipt.quantity} đơn vị ${receiving.name}.`, 'success');
                selected = receiving; page = 0;
                await load(); await history();
            } catch (error) { showError(error, document.querySelector('#receive-notice')); }
        });
        cancel.disabled = false;
    });
    document.querySelector('#history-prev').onclick = () => { if (page > 0) { page--; history(); } };
    document.querySelector('#history-next').onclick = () => { page++; history(); };
}

searchEvents(load);
load().then(() => {
    const selectedId = new URLSearchParams(location.search).get('beverageId');
    if (selectedId) {
        const item = stock.find(item => item.beverageId === selectedId);
        if (item) {
            if (!new URLSearchParams(location.search).get('q')) { document.querySelector('#search').value = item.code; render(); }
            if (manager) { selected = item; history(); }
        }
    }
}).catch(showError);
