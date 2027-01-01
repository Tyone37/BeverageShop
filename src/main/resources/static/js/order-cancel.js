import {api, id, showError, clearNotice} from './shop-api.js';

const form = document.querySelector('#order-cancel-form');
const submit = document.querySelector('#order-cancel-submit');
let sending = false;
form.onsubmit = async event => {
    event.preventDefault();
    if (sending || !form.reportValidity()) return;
    sending = true; submit.disabled = true; clearNotice(document.querySelector('#cancel-notice'));
    try {
        await api('orders/' + id(form.dataset.orderId) + '/cancel', {method: 'POST',
            body: {reason: document.querySelector('#order-cancel-reason').value.trim()}});
        location.reload();
    } catch (error) {
        showError(error, document.querySelector('#cancel-notice'));
        sending = false; submit.disabled = false;
    }
};
