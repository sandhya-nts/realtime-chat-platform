const API = '';
let token = localStorage.getItem('chatToken');
let currentUser = null;
let stompClient = null;
let activeConversationId = null;
let activeOtherUserId = null;

let peerConnection = null;
let localStream = null;
let currentCallId = null;
let videoEnabled = false;
let pendingIceCandidates = [];
let incomingCallInfo = null;
let callBusy = false;
let speechRecognition = null;
let callHistoryCache = [];
const processedSignals = new Set();
let acceptInProgress = false;
let offerInProgress = false;
let cleanupCallTimer = null;

const iceServers = {
    iceServers: [
        { urls: 'stun:stun.l.google.com:19302' },
        { urls: 'stun:stun1.l.google.com:19302' },
    ],
};

const els = {
    authStatus: document.getElementById('auth-status'),
    displayName: document.getElementById('displayName'),
    email: document.getElementById('email'),
    password: document.getElementById('password'),
    userList: document.getElementById('user-list'),
    conversationList: document.getElementById('conversation-list'),
    conversationTitle: document.getElementById('conversation-title'),
    messages: document.getElementById('messages'),
    messageForm: document.getElementById('message-form'),
    messageInput: document.getElementById('message-input'),
    sendBtn: document.getElementById('send-btn'),
    audioCallBtn: document.getElementById('audio-call-btn'),
    videoCallBtn: document.getElementById('video-call-btn'),
    hangupBtn: document.getElementById('hangup-btn'),
    callStatus: document.getElementById('call-status'),
    incomingCall: document.getElementById('incoming-call'),
    incomingCallLabel: document.getElementById('incoming-call-label'),
    acceptCallBtn: document.getElementById('accept-call-btn'),
    rejectCallBtn: document.getElementById('reject-call-btn'),
    videoArea: document.getElementById('video-area'),
    localVideo: document.getElementById('local-video'),
    remoteVideo: document.getElementById('remote-video'),
    callHistoryList: document.getElementById('call-history-list'),
    callDetail: document.getElementById('call-detail'),
    callDetailBack: document.getElementById('call-detail-back'),
    callDetailTitle: document.getElementById('call-detail-title'),
    callDetailMeta: document.getElementById('call-detail-meta'),
    callTranscriptList: document.getElementById('call-transcript-list'),
    callTranscriptEmpty: document.getElementById('call-transcript-empty'),
};

document.getElementById('register-btn').addEventListener('click', register);
document.getElementById('login-btn').addEventListener('click', login);
els.messageForm.addEventListener('submit', sendMessage);
els.messageInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault();
        els.messageForm.requestSubmit();
    }
});
els.audioCallBtn.addEventListener('click', () => startCall(false));
els.videoCallBtn.addEventListener('click', () => startCall(true));
els.hangupBtn.addEventListener('click', hangUp);
els.acceptCallBtn.addEventListener('click', acceptIncomingCall);
els.rejectCallBtn.addEventListener('click', rejectIncomingCall);
els.callDetailBack.addEventListener('click', hideCallDetail);

async function api(path, options = {}) {
    const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
    if (token) headers.Authorization = `Bearer ${token}`;
    const res = await fetch(API + path, { ...options, headers });
    if (!res.ok) {
        const err = await res.json().catch(() => ({ detail: res.statusText }));
        throw new Error(err.detail || 'Request failed');
    }
    if (res.status === 204) return null;
    return res.json();
}

async function register() {
    const body = {
        email: els.email.value,
        password: els.password.value,
        displayName: els.displayName.value,
    };
    const data = await api('/api/auth/register', { method: 'POST', body: JSON.stringify(body) });
    onAuth(data);
}

async function login() {
    const body = { email: els.email.value, password: els.password.value };
    const data = await api('/api/auth/login', { method: 'POST', body: JSON.stringify(body) });
    onAuth(data);
}

function isCurrentUser(userId) {
    return currentUser != null && Number(userId) === Number(currentUser.id);
}

function disconnectWebSocket() {
    if (window.conversationSub) {
        window.conversationSub.unsubscribe();
        window.conversationSub = null;
    }
    if (stompClient && stompClient.connected) {
        stompClient.disconnect();
    }
    stompClient = null;
}

function isSignalForMe(msg) {
    if (!currentUser) return false;
    const myId = Number(currentUser.id);
    const toId = msg.toUserId != null ? Number(msg.toUserId) : null;
    return toId == null || toId === myId;
}

async function openConversationForCall(msg) {
    const convId = Number(msg.conversationId);
    const otherId = isCurrentUser(msg.fromUserId) ? msg.toUserId : msg.fromUserId;
    try {
        const conversations = await api('/api/conversations');
        const conv = conversations.find((c) => Number(c.id) === convId);
        if (conv) {
            const other = conv.members.find((m) => !isCurrentUser(m.id));
            await selectConversation(conv.id, other?.id || otherId, other?.displayName || 'Chat');
            return true;
        }
        await selectConversation(convId, otherId, 'Chat');
        return true;
    } catch (e) {
        console.error('Could not open conversation for call', e);
        setCallStatus('Open the chat with this contact to receive calls');
        return false;
    }
}

function onAuth(data) {
    disconnectWebSocket();
    token = data.token;
    currentUser = data.user;
    localStorage.setItem('chatToken', token);
    activeConversationId = null;
    activeOtherUserId = null;
    cleanupCall();
    els.messages.innerHTML = '';
    els.conversationTitle.textContent = 'Select a conversation';
    els.authStatus.textContent = `Logged in as ${currentUser.displayName}`;
    connectWebSocket();
    loadUsers();
    loadConversations();
}

async function bootstrap() {
    if (!token) return;
    try {
        currentUser = await api('/api/auth/me');
        els.authStatus.textContent = `Logged in as ${currentUser.displayName}`;
        connectWebSocket();
        loadUsers();
        loadConversations();
    } catch {
        localStorage.removeItem('chatToken');
        token = null;
    }
}

function connectWebSocket() {
    if (stompClient && stompClient.connected) {
        return;
    }
    if (stompClient) {
        disconnectWebSocket();
    }
    const socket = new SockJS('/ws');
    stompClient = Stomp.over(socket);
    stompClient.debug = () => {};
    stompClient.connect(
        { Authorization: `Bearer ${token}`, token },
        () => {
            stompClient.subscribe('/user/queue/signals', onSignal);
            stompClient.subscribe('/user/queue/receipts', onReceipt);
        },
        (err) => console.error('WS error', err)
    );
}

async function loadUsers() {
    const users = await api('/api/users');
    els.userList.innerHTML = '';
    users.filter((u) => !isCurrentUser(u.id)).forEach((user) => {
        const li = document.createElement('li');
        li.textContent = `${user.displayName} (${user.email})`;
        li.onclick = () => openConversationWith(user.id, user.displayName);
        els.userList.appendChild(li);
    });
}

async function loadConversations() {
    const conversations = await api('/api/conversations');
    els.conversationList.innerHTML = '';
    conversations.forEach((conv) => {
        const other = conv.members.find((m) => !isCurrentUser(m.id));
        const li = document.createElement('li');
        const name = other ? other.displayName : `Conversation ${conv.id}`;
        const badge = conv.unreadCount > 0
            ? `<span class="unread-badge">${conv.unreadCount}</span>`
            : '';
        li.innerHTML = `${escapeHtml(name)}${badge}`;
        li.onclick = () => selectConversation(conv.id, other?.id, other?.displayName || 'Chat');
        els.conversationList.appendChild(li);
    });
}

async function openConversationWith(otherUserId, title) {
    const conv = await api('/api/conversations', {
        method: 'POST',
        body: JSON.stringify({ otherUserId }),
    });
    const other = conv.members.find((m) => !isCurrentUser(m.id));
    await selectConversation(conv.id, other?.id || otherUserId, title);
    loadConversations();
}

async function selectConversation(conversationId, otherUserId, title) {
    if (!currentUser) return;
    activeConversationId = conversationId;
    activeOtherUserId = otherUserId;
    els.conversationTitle.textContent = title;
    els.messageInput.disabled = false;
    els.sendBtn.disabled = false;
    setCallControlsEnabled(false);
    setCallStatus('Ready to call');
    els.messages.innerHTML = '';
    if (stompClient && stompClient.connected) {
        if (window.conversationSub) window.conversationSub.unsubscribe();
        window.conversationSub = stompClient.subscribe(
            `/topic/conversation.${conversationId}`,
            (frame) => onConversationEvent(JSON.parse(frame.body))
        );
    }
    const page = await api(`/api/conversations/${conversationId}/messages?page=0&size=100`);
    page.content.forEach(appendMessage);
    await markConversationRead(conversationId);
    hideCallDetail();
    await loadCallHistory();
}

function onConversationEvent(payload) {
    if (Number(payload.conversationId) !== Number(activeConversationId)) {
        return;
    }
    if (payload.type === 'MESSAGE_STATUS') {
        onReceipt({ body: JSON.stringify(payload) });
        return;
    }
    if (payload.type !== 'CHAT_MESSAGE') {
        return;
    }
    appendMessage(payload);
    if (!isCurrentUser(payload.senderId)) {
        acknowledgeActiveMessage(payload.conversationId);
    }
}

async function acknowledgeActiveMessage(conversationId) {
    await markConversationDelivered(conversationId);
    await markConversationRead(conversationId);
}

function onReceipt(frame) {
    const payload = typeof frame.body === 'string' ? JSON.parse(frame.body) : frame;
    if (payload.type !== 'MESSAGE_STATUS' || !isCurrentUser(payload.senderId)) return;
    updateMessageStatus(payload.messageId, payload.status);
}

function renderTicks(status) {
    if (!status || status === 'SENT') {
        return '<span class="ticks" title="Sent">✓</span>';
    }
    const readClass = status === 'READ' ? ' read' : '';
    const title = status === 'READ' ? 'Read' : 'Delivered';
    return `<span class="ticks${readClass}" title="${title}">✓✓</span>`;
}

function applyMessageLayout(el, payload) {
    const mine = isCurrentUser(payload.senderId);
    el.className = `message ${mine ? 'message-sent' : 'message-received'}`;
    el.dataset.senderId = payload.senderId;
    const meta = el.querySelector('.meta');
    if (meta) {
        meta.textContent = mine
            ? new Date(payload.sentAt).toLocaleTimeString()
            : `${payload.senderDisplayName} · ${new Date(payload.sentAt).toLocaleTimeString()}`;
    }
    const tick = el.querySelector('.ticks');
    if (tick && !mine) {
        tick.remove();
    }
}

function appendMessage(msg) {
    const payload = msg.type === 'CHAT_MESSAGE' ? msg : msg;
    if (payload.type === 'MESSAGE_STATUS' || payload.id == null) return;
    const existing = els.messages.querySelector(`[data-message-id="${payload.id}"]`);
    if (existing) {
        applyMessageLayout(existing, payload);
        if (isCurrentUser(payload.senderId) && payload.readStatus) {
            updateMessageStatus(payload.id, payload.readStatus);
        }
        return;
    }
    const mine = isCurrentUser(payload.senderId);
    const div = document.createElement('div');
    div.dataset.messageId = payload.id;
    div.dataset.senderId = payload.senderId;
    const ticks = mine ? renderTicks(payload.readStatus || 'SENT') : '';
    const metaText = mine
        ? new Date(payload.sentAt).toLocaleTimeString()
        : `${escapeHtml(payload.senderDisplayName)} · ${new Date(payload.sentAt).toLocaleTimeString()}`;
    div.innerHTML = `<div class="meta">${metaText}</div><div class="bubble"><span class="text">${escapeHtml(payload.content)}</span>${ticks}</div>`;
    applyMessageLayout(div, payload);
    els.messages.appendChild(div);
    els.messages.scrollTop = els.messages.scrollHeight;
}

function updateMessageStatus(messageId, status) {
    const el = els.messages.querySelector(`[data-message-id="${messageId}"]`);
    if (!el) return;
    const bubble = el.querySelector('.bubble');
    if (!bubble) return;
    let tick = bubble.querySelector('.ticks');
    if (!tick) {
        bubble.insertAdjacentHTML('beforeend', renderTicks(status));
        return;
    }
    tick.outerHTML = renderTicks(status);
}

async function markConversationRead(conversationId) {
    if (!conversationId) return;
    try {
        await api(`/api/conversations/${conversationId}/read-receipts/read`, { method: 'POST' });
        loadConversations();
    } catch (e) {
        console.error('Mark read failed', e);
    }
}

async function markConversationDelivered(conversationId) {
    if (!conversationId) return;
    try {
        await api(`/api/conversations/${conversationId}/read-receipts/delivered`, { method: 'POST' });
    } catch (e) {
        console.error('Mark delivered failed', e);
    }
}

function escapeHtml(text) {
    const d = document.createElement('div');
    d.textContent = text;
    return d.innerHTML;
}

function sendMessage(e) {
    e.preventDefault();
    const content = els.messageInput.value.trim();
    if (!content || !activeConversationId) return;
    stompClient.send('/app/chat.send', {}, JSON.stringify({ conversationId: activeConversationId, content }));
    els.messageInput.value = '';
}

function inviteIsVideo(payload) {
    if (!payload) return false;
    if (payload.video === true || payload.video === 'true') return true;
    if (payload.call && (payload.call.videoCall === true || payload.call.videoCall === 'true')) {
        return true;
    }
    return false;
}

function sdpHasVideo(sdp) {
    return typeof sdp === 'string' && /m=video/i.test(sdp);
}

function syncVideoModeFromInvite(msg) {
    if (inviteIsVideo(msg.payload)) {
        videoEnabled = true;
    }
}

function syncVideoModeFromSdp(sdp) {
    if (sdpHasVideo(sdp)) {
        videoEnabled = true;
    }
}

function setCallStatus(text) {
    els.callStatus.textContent = text;
}

function setCallControlsEnabled(inCall) {
    const canCall = !!activeConversationId && !!activeOtherUserId && !callBusy;
    els.audioCallBtn.disabled = !canCall || inCall;
    els.videoCallBtn.disabled = !canCall || inCall;
    els.hangupBtn.disabled = !inCall;
}

function showIncomingCall(label) {
    els.incomingCallLabel.textContent = label;
    els.incomingCall.classList.remove('hidden');
}

function hideIncomingCall() {
    els.incomingCall.classList.add('hidden');
    incomingCallInfo = null;
}

function updateCallVideoUI() {
    const remoteHasVideo = els.remoteVideo.srcObject
        && els.remoteVideo.srcObject.getVideoTracks().length > 0;
    const localHasVideo = localStream
        && localStream.getVideoTracks().some((t) => t.readyState === 'live');
    const showPanel = videoEnabled || remoteHasVideo || localHasVideo;
    if (!showPanel) {
        hideVideoArea();
        return;
    }
    els.videoArea.classList.remove('hidden');
    els.localVideo.classList.toggle('hidden', !localHasVideo);
    const pipLabel = document.querySelector('.pip-label');
    if (pipLabel) pipLabel.classList.toggle('hidden', !localHasVideo);
}

function hideVideoArea() {
    els.videoArea.classList.add('hidden');
    els.localVideo.classList.add('hidden');
    const pipLabel = document.querySelector('.pip-label');
    if (pipLabel) pipLabel.classList.add('hidden');
}

function attachRemoteStream(stream) {
    els.remoteVideo.srcObject = stream;
    els.remoteVideo.muted = false;
    if (stream.getVideoTracks().length > 0) {
        videoEnabled = true;
    }
    updateCallVideoUI();
    if (stream.getAudioTracks().length > 0 && !videoEnabled) {
        els.videoArea.classList.remove('hidden');
        els.localVideo.classList.add('hidden');
        const pipLabel = document.querySelector('.pip-label');
        if (pipLabel) pipLabel.classList.add('hidden');
    }
    els.remoteVideo.play().catch(() => {});
}

function isCameraMissingError(err) {
    const name = err && err.name ? err.name : '';
    return name === 'NotFoundError'
        || name === 'DevicesNotFoundError'
        || name === 'OverconstrainedError';
}

function mediaErrorMessage(err) {
    const name = err && err.name ? err.name : '';
    if (!window.isSecureContext) {
        return 'Camera needs a secure page. Open http://localhost:8085 (not an IP address over HTTP).';
    }
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        return 'This browser does not support camera access. Use Chrome or Edge.';
    }
    if (name === 'NotAllowedError' || name === 'PermissionDeniedError') {
        return 'Camera blocked. Click the lock icon near the address bar → allow Camera and Microphone → reload.';
    }
    if (name === 'NotFoundError' || name === 'DevicesNotFoundError') {
        return 'No camera on this device — use Audio call or plug in a webcam.';
    }
    if (name === 'NotReadableError' || name === 'TrackStartError') {
        return 'Camera is busy (another app may be using it). Close other apps and try again.';
    }
    if (name === 'OverconstrainedError') {
        return 'Camera does not support the requested mode.';
    }
    return err && err.message ? err.message : 'Could not open camera';
}

async function acquireLocalMedia(wantVideo) {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        throw Object.assign(new Error('MediaDevices unavailable'), { name: 'NotSupportedError' });
    }

    const videoAttempts = [
        { audio: true, video: { facingMode: 'user', width: { ideal: 1280 }, height: { ideal: 720 } } },
        { audio: true, video: { facingMode: 'user' } },
        { audio: true, video: true },
    ];

    let lastError = null;

    if (wantVideo) {
        for (const constraints of videoAttempts) {
            try {
                const stream = await navigator.mediaDevices.getUserMedia(constraints);
                return { stream, videoActive: true };
            } catch (err) {
                lastError = err;
                console.warn('getUserMedia failed, trying next constraints', constraints, err);
            }
        }
        if (lastError && isCameraMissingError(lastError)) {
            try {
                const stream = await navigator.mediaDevices.getUserMedia({ audio: true, video: false });
                return { stream, videoActive: false, noCameraFallback: true };
            } catch (audioErr) {
                throw audioErr;
            }
        }
        throw lastError || new Error('Could not access media devices');
    }

    try {
        const stream = await navigator.mediaDevices.getUserMedia({ audio: true, video: false });
        return { stream, videoActive: false };
    } catch (err) {
        throw err;
    }
}

function bindLocalStream(stream) {
    localStream = stream;
    els.localVideo.srcObject = stream;
    els.localVideo.muted = true;
    updateCallVideoUI();
    els.localVideo.play().catch(() => {});
}

async function previewLocalVideo() {
    await releaseMedia();
    const media = await acquireLocalMedia(true);
    bindLocalStream(media.stream);
    videoEnabled = media.videoActive;
    return media;
}

async function tryPreviewLocalVideo() {
    try {
        const media = await previewLocalVideo();
        return { ok: true, videoActive: media.videoActive, noCameraFallback: media.noCameraFallback };
    } catch (err) {
        console.warn('Camera preview skipped', err);
        return { ok: false, err };
    }
}

function serializePayload(payload) {
    if (!payload) return null;
    if (payload.type && payload.sdp) {
        return { type: payload.type, sdp: payload.sdp };
    }
    if (payload.candidate) {
        return payload.toJSON ? payload.toJSON() : payload;
    }
    return payload;
}

function sendSignal(type, payload) {
    if (!stompClient || !stompClient.connected) {
        setCallStatus('Not connected — refresh and log in again');
        return false;
    }
    if (!activeConversationId || !activeOtherUserId) {
        setCallStatus('Select a conversation first');
        return false;
    }
    stompClient.send('/app/signal', {}, JSON.stringify({
        type,
        callId: currentCallId,
        conversationId: Number(activeConversationId),
        fromUserId: Number(currentUser.id),
        toUserId: Number(activeOtherUserId),
        payload: serializePayload(payload),
    }));
    return true;
}

function signalDedupeKey(msg) {
    if (msg.type === 'RTC_ICE') {
        const c = msg.payload && msg.payload.candidate ? msg.payload.candidate : '';
        return `ICE|${msg.callId}|${c}`;
    }
    return `${msg.type}|${msg.callId}|${msg.fromUserId}|${msg.toUserId}`;
}

function shouldProcessSignal(msg) {
    const key = signalDedupeKey(msg);
    if (processedSignals.has(key)) {
        return false;
    }
    processedSignals.add(key);
    if (msg.type !== 'RTC_ICE') {
        setTimeout(() => processedSignals.delete(key), 8000);
    }
    return true;
}

function waitForStompConnected(timeoutMs = 8000) {
    return new Promise((resolve, reject) => {
        if (stompClient && stompClient.connected) {
            resolve();
            return;
        }
        const started = Date.now();
        const timer = setInterval(() => {
            if (stompClient && stompClient.connected) {
                clearInterval(timer);
                resolve();
            } else if (Date.now() - started > timeoutMs) {
                clearInterval(timer);
                reject(new Error('WebSocket not connected'));
            }
        }, 150);
    });
}

async function startCall(withVideo) {
    if (!activeConversationId || !activeOtherUserId) {
        setCallStatus('Select a conversation first');
        return;
    }
    try {
        await waitForStompConnected();
    } catch {
        setCallStatus('Not connected — refresh and log in again');
        connectWebSocket();
        return;
    }
    if (callBusy) {
        setCallStatus('Already in a call');
        return;
    }
    cancelScheduledCleanup();
    cleanupCall(false);
    videoEnabled = withVideo;
    callBusy = true;
    setCallControlsEnabled(true);
    setCallStatus(withVideo ? 'Starting video call…' : 'Calling…');
    let inviteAsVideo = withVideo;
    if (withVideo) {
        const preview = await tryPreviewLocalVideo();
        if (preview.ok) {
            inviteAsVideo = preview.videoActive;
            if (preview.noCameraFallback) {
                setCallStatus('No camera found — placing audio call instead');
            }
        } else if (isCameraMissingError(preview.err)) {
            videoEnabled = false;
            inviteAsVideo = false;
            setCallStatus('No camera found — placing audio call instead');
        } else {
            setCallStatus(`${mediaErrorMessage(preview.err)} — will retry when connected.`);
        }
    }
    if (!sendSignal('CALL_INVITE', { video: inviteAsVideo })) {
        callBusy = false;
        setCallControlsEnabled(false);
    }
}

async function releaseMedia() {
    if (localStream) {
        localStream.getTracks().forEach((t) => t.stop());
        localStream = null;
    }
    els.localVideo.srcObject = null;
    els.remoteVideo.srcObject = null;
}

async function ensureMedia() {
    if (localStream) {
        const audioLive = localStream.getAudioTracks().some((t) => t.readyState === 'live');
        const videoLive = localStream.getVideoTracks().some((t) => t.readyState === 'live');
        if (audioLive && (!videoEnabled || videoLive)) {
            bindLocalStream(localStream);
            return localStream;
        }
    }
    await releaseMedia();
    try {
        const media = await acquireLocalMedia(videoEnabled);
        bindLocalStream(media.stream);
        if (!media.videoActive) {
            videoEnabled = false;
            if (media.noCameraFallback) {
                setCallStatus('No camera — connected with audio only');
            }
        }
        return localStream;
    } catch (err) {
        console.error('getUserMedia failed', err);
        if (videoEnabled && isCameraMissingError(err)) {
            videoEnabled = false;
            try {
                const media = await acquireLocalMedia(false);
                bindLocalStream(media.stream);
                setCallStatus('No camera — connected with audio only');
                return localStream;
            } catch (audioErr) {
                setCallStatus(mediaErrorMessage(audioErr));
                throw audioErr;
            }
        }
        setCallStatus(mediaErrorMessage(err));
        throw err;
    }
}

function toSessionDescription(payload) {
    if (!payload || !payload.sdp) {
        throw new Error('Invalid session description');
    }
    return new RTCSessionDescription({
        type: payload.type,
        sdp: payload.sdp,
    });
}

function toIceCandidateInit(payload) {
    if (!payload) return null;
    const candidate = typeof payload.candidate === 'string' ? payload.candidate.trim() : '';
    if (!candidate || !candidate.startsWith('candidate:')) {
        return null;
    }
    const init = { candidate };
    if (payload.sdpMid != null && payload.sdpMid !== '') {
        init.sdpMid = String(payload.sdpMid);
    }
    if (payload.sdpMLineIndex != null && payload.sdpMLineIndex !== '') {
        const idx = Number(payload.sdpMLineIndex);
        if (!Number.isNaN(idx)) {
            init.sdpMLineIndex = idx;
        }
    }
    return init;
}

function isIgnorableIceError(err) {
    const state = peerConnection?.connectionState;
    if (state === 'connected' || state === 'completed') {
        return true;
    }
    return err && (err.name === 'OperationError' || err.name === 'InvalidStateError');
}

async function addIceCandidateSafe(payload) {
    if (!peerConnection || peerConnection.signalingState === 'closed') {
        return;
    }
    const init = toIceCandidateInit(payload);
    if (!init) {
        return;
    }
    if (!peerConnection.remoteDescription) {
        pendingIceCandidates.push(init);
        return;
    }
    try {
        await peerConnection.addIceCandidate(init);
    } catch (err) {
        if (isIgnorableIceError(err)) {
            return;
        }
        try {
            await peerConnection.addIceCandidate({ candidate: init.candidate });
        } catch (fallbackErr) {
            if (!isIgnorableIceError(fallbackErr)) {
                console.warn('ICE candidate skipped', init, fallbackErr);
            }
        }
    }
}

async function queueIceCandidate(payload) {
    await addIceCandidateSafe(payload);
}

async function flushIceCandidates() {
    if (!peerConnection?.remoteDescription) {
        return;
    }
    const queued = pendingIceCandidates.splice(0, pendingIceCandidates.length);
    for (const init of queued) {
        try {
            await peerConnection.addIceCandidate(init);
        } catch (err) {
            if (!isIgnorableIceError(err)) {
                try {
                    await peerConnection.addIceCandidate({ candidate: init.candidate });
                } catch (fallbackErr) {
                    if (!isIgnorableIceError(fallbackErr)) {
                        console.warn('Flush ICE skipped', init, fallbackErr);
                    }
                }
            }
        }
    }
}

async function createPeerConnection() {
    pendingIceCandidates = [];
    if (peerConnection) {
        peerConnection.close();
        peerConnection = null;
    }
    peerConnection = new RTCPeerConnection(iceServers);
    peerConnection.onicecandidate = (e) => {
        if (e.candidate) {
            sendSignal('RTC_ICE', e.candidate.toJSON ? e.candidate.toJSON() : e.candidate);
        }
    };
    peerConnection.ontrack = (e) => {
        const stream = e.streams && e.streams[0] ? e.streams[0] : new MediaStream([e.track]);
        attachRemoteStream(stream);
    };
    peerConnection.onconnectionstatechange = () => {
        const state = peerConnection?.connectionState;
        if (state === 'connected') {
            setCallStatus(videoEnabled ? 'In video call' : 'In audio call');
            setCallControlsEnabled(true);
            startCallTranscription();
        } else if (state === 'failed' || state === 'disconnected') {
            setCallStatus('Connection failed — try again');
        }
    };
    const stream = await ensureMedia();
    stream.getTracks().forEach((track) => peerConnection.addTrack(track, stream));
}

async function createAndSendOffer() {
    const offer = await peerConnection.createOffer({
        offerToReceiveAudio: true,
        offerToReceiveVideo: videoEnabled,
    });
    await peerConnection.setLocalDescription(offer);
    sendSignal('RTC_OFFER', offer);
}

async function onSignal(frame) {
    const msg = JSON.parse(frame.body);
    if (!isSignalForMe(msg)) return;
    if (!shouldProcessSignal(msg)) return;
    try {
        await handleSignalMessage(msg);
    } catch (err) {
        console.error('Signal handling failed', msg.type, err);
        setCallStatus(mediaErrorMessage(err) || 'Call error — try again');
        cleanupCall();
    }
}

async function handleSignalMessage(msg) {
    switch (msg.type) {
        case 'CALL_INVITE':
            await handleCallInvite(msg);
            break;
        case 'CALL_ACCEPT':
            await handleCallAccept(msg);
            break;
        case 'CALL_REJECT':
            setCallStatus('Call declined');
            cleanupCall();
            break;
        case 'CALL_END':
            setCallStatus('Call ended');
            cleanupCall();
            break;
        case 'RTC_OFFER':
            await handleRtcOffer(msg);
            break;
        case 'RTC_ANSWER':
            await handleRtcAnswer(msg);
            break;
        case 'RTC_ICE':
            await queueIceCandidate(msg.payload);
            break;
        default:
            break;
    }
}

async function handleCallInvite(msg) {
    currentCallId = msg.callId;
    syncVideoModeFromInvite(msg);
    if (Number(msg.conversationId) !== Number(activeConversationId)) {
        const opened = await openConversationForCall(msg);
        if (!opened) return;
    }
    if (isCurrentUser(msg.fromUserId)) {
        callBusy = true;
        setCallControlsEnabled(true);
        setCallStatus(videoEnabled ? 'Ringing (video)…' : 'Ringing…');
        return;
    }
    callBusy = true;
    setCallControlsEnabled(true);
    if (incomingCallInfo && incomingCallInfo.callId === msg.callId) {
        return;
    }
    incomingCallInfo = msg;
    const label = videoEnabled ? 'Incoming video call' : 'Incoming audio call';
    showIncomingCall(label);
    setCallStatus(label);
}

async function handleCallAccept(msg) {
    if (isCurrentUser(msg.fromUserId) || acceptInProgress) {
        return;
    }
    if (Number(msg.conversationId) !== Number(activeConversationId)) {
        await openConversationForCall(msg);
    }
    acceptInProgress = true;
    currentCallId = msg.callId;
    if (msg.payload && msg.payload.video != null) {
        videoEnabled = msg.payload.video === true || msg.payload.video === 'true';
    }
    hideIncomingCall();
    setCallStatus('Connecting…');
    try {
        await createPeerConnection();
        await createAndSendOffer();
    } catch (err) {
        console.error('Failed to start call', err);
        setCallStatus(mediaErrorMessage(err));
        hangUp();
    } finally {
        acceptInProgress = false;
    }
}

async function handleRtcOffer(msg) {
    if (offerInProgress) return;
    if (Number(msg.conversationId) !== Number(activeConversationId)) {
        await openConversationForCall(msg);
    }
    offerInProgress = true;
    currentCallId = msg.callId;
    hideIncomingCall();
    setCallStatus('Connecting…');
    syncVideoModeFromSdp(msg.payload?.sdp);
    try {
        await createPeerConnection();
        await peerConnection.setRemoteDescription(toSessionDescription(msg.payload));
        await flushIceCandidates();
        const answer = await peerConnection.createAnswer({
            offerToReceiveAudio: true,
            offerToReceiveVideo: videoEnabled,
        });
        await peerConnection.setLocalDescription(answer);
        sendSignal('RTC_ANSWER', answer);
        setCallStatus(videoEnabled ? 'In video call' : 'In audio call');
        setCallControlsEnabled(true);
        updateCallVideoUI();
    } catch (err) {
        console.error('Failed to join call', err);
        setCallStatus(mediaErrorMessage(err));
        hangUp();
    } finally {
        offerInProgress = false;
    }
}

async function handleRtcAnswer(msg) {
    if (Number(msg.conversationId) !== Number(activeConversationId)) {
        return;
    }
    if (!peerConnection) return;
    syncVideoModeFromSdp(msg.payload?.sdp);
    await peerConnection.setRemoteDescription(toSessionDescription(msg.payload));
    await flushIceCandidates();
    setCallStatus(videoEnabled ? 'In video call' : 'In audio call');
    setCallControlsEnabled(true);
    updateCallVideoUI();
}

async function acceptIncomingCall() {
    if (!incomingCallInfo) return;
    currentCallId = incomingCallInfo.callId;
    syncVideoModeFromInvite(incomingCallInfo);
    hideIncomingCall();
    setCallStatus('Connecting…');
    let acceptAsVideo = videoEnabled;
    if (videoEnabled) {
        const preview = await tryPreviewLocalVideo();
        if (preview.ok) {
            acceptAsVideo = preview.videoActive;
            if (preview.noCameraFallback) {
                setCallStatus('No camera found — joining with audio only');
            }
        } else if (isCameraMissingError(preview.err)) {
            videoEnabled = false;
            acceptAsVideo = false;
            setCallStatus('No camera found — joining with audio only');
        }
    }
    if (!sendSignal('CALL_ACCEPT', { video: acceptAsVideo })) {
        setCallStatus('Could not send accept — check connection');
    }
}

function rejectIncomingCall() {
    if (!incomingCallInfo && !currentCallId) return;
    sendSignal('CALL_REJECT', null);
    setCallStatus('Call declined');
    cleanupCall();
}

function cancelScheduledCleanup() {
    if (cleanupCallTimer) {
        clearTimeout(cleanupCallTimer);
        cleanupCallTimer = null;
    }
}

function scheduleCleanupCall(delayMs = 400) {
    cancelScheduledCleanup();
    cleanupCallTimer = setTimeout(() => {
        cleanupCallTimer = null;
        cleanupCall();
    }, delayMs);
}

function hangUp() {
    if (currentCallId) {
        sendSignal('CALL_END', null);
    }
    scheduleCleanupCall();
}

function formatCallDuration(seconds) {
    if (seconds == null) return '';
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return m > 0 ? `${m}m ${s}s` : `${s}s`;
}

function formatCallStatusLabel(call) {
    switch (call.status) {
        case 'MISSED': return call.outgoing ? 'Missed' : 'Missed call';
        case 'REJECTED': return call.outgoing ? 'Declined' : 'Declined';
        case 'RINGING': return 'Ringing';
        case 'ACTIVE': return 'In progress';
        case 'ENDED': return call.durationSeconds != null ? formatCallDuration(call.durationSeconds) : 'Completed';
        default: return call.status;
    }
}

function formatCallIcon(call) {
    const dir = call.outgoing ? '↗' : '↙';
    const type = call.videoCall ? '📹' : '🎧';
    return `${dir} ${type}`;
}

async function loadCallHistory() {
    if (!activeConversationId) {
        els.callHistoryList.innerHTML = '';
        return;
    }
    try {
        callHistoryCache = await api(`/api/conversations/${activeConversationId}/calls`);
        renderCallHistory();
    } catch (e) {
        console.error('Load call history failed', e);
        els.callHistoryList.innerHTML = '<li class="muted">Could not load call history</li>';
    }
}

function renderCallHistory() {
    els.callHistoryList.innerHTML = '';
    if (!callHistoryCache.length) {
        els.callHistoryList.innerHTML = '<li class="muted" style="cursor:default;padding:0.5rem">No calls yet</li>';
        return;
    }
    callHistoryCache.forEach((call) => {
        const li = document.createElement('li');
        li.className = 'call-history-item';
        if (call.status === 'MISSED' || call.status === 'REJECTED') {
            li.classList.add('missed');
        }
        const when = new Date(call.endedAt || call.startedAt || call.createdAt).toLocaleString();
        const preview = call.transcriptPreview
            ? `<div class="call-history-preview">"${escapeHtml(call.transcriptPreview)}"</div>`
            : '';
        li.innerHTML = `
            <div class="call-history-row">${formatCallIcon(call)} ${escapeHtml(call.otherPartyName)}</div>
            <div class="call-history-meta">${formatCallStatusLabel(call)} · ${when}</div>
            ${preview}
        `;
        li.onclick = () => showCallDetail(call.id);
        els.callHistoryList.appendChild(li);
    });
}

async function showCallDetail(callId) {
    if (!activeConversationId) return;
    try {
        const detail = await api(`/api/conversations/${activeConversationId}/calls/${callId}`);
        const s = detail.summary;
        const lines = Array.isArray(detail.transcript) ? detail.transcript : [];
        els.callDetailTitle.textContent = `${s.videoCall ? 'Video' : 'Audio'} call with ${s.otherPartyName}`;
        els.callDetailMeta.textContent = `${s.outgoing ? 'Outgoing' : 'Incoming'} · ${formatCallStatusLabel(s)} · ${new Date(s.endedAt || s.createdAt).toLocaleString()}`;
        els.callTranscriptList.innerHTML = '';
        if (!lines.length) {
            const expected = (s.transcriptLineCount || 0) > 0;
            els.callTranscriptEmpty.textContent = expected
                ? 'Transcript could not be loaded. Refresh and try again.'
                : 'No speech captured for this call.';
            els.callTranscriptEmpty.classList.remove('hidden');
        } else {
            els.callTranscriptEmpty.textContent = 'No speech captured for this call.';
            els.callTranscriptEmpty.classList.add('hidden');
            lines.forEach((line) => {
                const li = document.createElement('li');
                li.className = 'call-transcript-line';
                li.innerHTML = `
                    <div class="speaker">${escapeHtml(line.speakerDisplayName)}</div>
                    <div class="text">${escapeHtml(line.content)}</div>
                    <div class="time">${new Date(line.spokenAt).toLocaleTimeString()}</div>
                `;
                els.callTranscriptList.appendChild(li);
            });
        }
        els.callDetail.classList.remove('hidden');
    } catch (e) {
        console.error('Load call detail failed', e);
        setCallStatus('Could not load call record');
    }
}

function hideCallDetail() {
    els.callDetail.classList.add('hidden');
}

function stopCallTranscription() {
    if (speechRecognition) {
        try {
            speechRecognition.stop();
        } catch (_) { /* ignore */ }
        speechRecognition = null;
    }
}

async function saveTranscriptLine(text) {
    const callId = currentCallId;
    const conversationId = activeConversationId;
    if (!callId || !conversationId || !text.trim()) return;
    try {
        await api(`/api/conversations/${conversationId}/calls/${callId}/transcript`, {
            method: 'POST',
            body: JSON.stringify({ content: text.trim() }),
        });
    } catch (e) {
        console.error('Save transcript failed', e);
    }
}

function startCallTranscription() {
    stopCallTranscription();
    const SpeechRecognitionCtor = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognitionCtor) {
        console.warn('Speech recognition not supported in this browser');
        return;
    }
    speechRecognition = new SpeechRecognitionCtor();
    speechRecognition.continuous = true;
    speechRecognition.interimResults = false;
    speechRecognition.lang = 'en-US';
    speechRecognition.onresult = (event) => {
        for (let i = event.resultIndex; i < event.results.length; i++) {
            if (event.results[i].isFinal) {
                const text = event.results[i][0].transcript.trim();
                if (text) saveTranscriptLine(text);
            }
        }
    };
    speechRecognition.onend = () => {
        if (callBusy && currentCallId && speechRecognition) {
            try {
                speechRecognition.start();
            } catch (_) { /* ignore */ }
        }
    };
    speechRecognition.onerror = (e) => {
        console.warn('Speech recognition error', e.error);
    };
    try {
        speechRecognition.start();
    } catch (e) {
        console.warn('Could not start speech recognition', e);
    }
}

function cleanupCall(resetStatus = true) {
    cancelScheduledCleanup();
    stopCallTranscription();
    hideIncomingCall();
    hideVideoArea();
    pendingIceCandidates = [];
    if (peerConnection) {
        peerConnection.close();
        peerConnection = null;
    }
    releaseMedia();
    callBusy = false;
    currentCallId = null;
    acceptInProgress = false;
    offerInProgress = false;
    processedSignals.clear();
    setCallControlsEnabled(false);
    if (resetStatus) {
        setCallStatus(activeConversationId ? 'Ready to call' : 'Select a chat to call');
    }
    if (activeConversationId) {
        loadCallHistory();
    }
}

bootstrap();
