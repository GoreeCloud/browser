import QtQuick
import QtWebEngine

// Shows the page and nothing else. The real interface arrives in 0.1, from approved drawings.
Window {
    id: root
    width: 1100
    height: 800
    visible: true
    color: "#13294B"

    property int selected: -1
    property var tabs: []
    // No website opens until a blank page has proved that the sandbox is on.
    property bool checked: false
    property bool safe: false
    property var waiting: []

    WebEngineView {
        id: probe
        visible: false
        url: "about:blank"
        onLoadingChanged: info => {
            if (root.checked || info.status === WebEngineView.LoadStartedStatus) return
            root.safe = control.sandboxed(probe.renderProcessPid)
            root.checked = true
            root.waiting.forEach(start => start())
            root.waiting = []
        }
    }

    WebEngineProfilePrototype {
        id: space
        storageName: control.options.space
        persistentStoragePath: control.options.data + "/storage"
        cachePath: control.options.data + "/cache"
    }

    Component {
        id: page
        WebEngineView {
            property string problem: ""
            property int stopped: 0
            anchors.fill: parent
            profile: space.instance()
            settings.playbackRequiresUserGesture: false
            settings.webRTCPublicInterfacesOnly: true
            settings.dnsPrefetchEnabled: false
            onLoadingChanged: info => {
                if (info.status === WebEngineView.LoadFailedStatus) problem = info.errorString || "failed"
                if (info.status === WebEngineView.LoadStartedStatus) problem = ""
            }
            onRenderProcessTerminated: (status, code) => { stopped += 1; problem = "This page stopped" }
            onAuthenticationDialogRequested: request => {
                const proxy = control.options.proxy
                request.accepted = true
                // Only this Space's own proxy gets this Space's sign-in. No page ever does.
                if (request.type === AuthenticationDialogRequest.AuthenticationTypeProxy && proxy && proxy.username)
                    request.dialogAccept(proxy.username, proxy.password)
                else
                    request.dialogReject()
            }
        }
    }

    function show(index) {
        selected = index
        tabs.forEach((tab, i) => { tab.visible = i === index })
        if (tabs[index]) tabs[index].forceActiveFocus()
    }

    function load(tab, order) {
        const start = () => {
            if (!safe) tab.problem = "The page sandbox is off"
            else if (order.restore) control.restoreTab(tab.history, order.restore)
            else tab.url = order.url
        }
        if (checked) start()
        else waiting.push(start)
    }

    function obey(order) {
        const tab = tabs[order.index ?? selected]
        let done = true
        switch (order.do) {
        case "open":
            tabs.push(page.createObject(root.contentItem))
            show(tabs.length - 1)
            load(tabs[selected], order)
            break
        case "select": show(order.index); break
        case "freeze": tab.lifecycleState = WebEngineView.LifecycleState.Discarded; break
        case "save": done = control.saveTab(tab.history, order.path); break
        }
        return JSON.stringify({ done: done, selected: selected, tabs: tabs.map(t => ({
            url: String(t.url), title: t.title, loading: t.loading, problem: t.problem, stopped: t.stopped,
            pid: t.renderProcessPid, discarded: t.lifecycleState === WebEngineView.LifecycleState.Discarded })) })
    }
}
