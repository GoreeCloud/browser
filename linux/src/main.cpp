// The Linux engine proof. One process is one Space, because Qt WebEngine has one proxy per process.
#include <QDataStream>
#include <QFile>
#include <QGuiApplication>
#include <QJsonDocument>
#include <QJsonObject>
#include <QNetworkProxy>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QQuickWindow>
#include <QSocketNotifier>
#include <QWebEngineGlobalSettings>
#include <QWebEngineHistory>
#include <QtWebEngineCore/qtwebenginecoreglobal.h>
#include <QtWebEngineQuick/qtwebenginequickglobal.h>
#include <iostream>
#include <string>
#include <unistd.h>

class Control : public QObject {
    Q_OBJECT
    Q_PROPERTY(QJsonObject options MEMBER options CONSTANT)
public:
    QJsonObject options;

    // Is this page process really locked in? The engine does not say so when it is only half protected.
    // It needs its own view of the system's processes (NSpid) and a filter on system calls (Seccomp).
    Q_INVOKABLE bool sandboxed(qint64 pid) {
        QFile file(QStringLiteral("/proc/%1/status").arg(pid));
        if (pid <= 0 || !file.open(QIODevice::ReadOnly)) return false;
        bool filtered = false, apart = false;
        for (const QByteArray &line : file.readAll().split('\n')) {
            if (line.startsWith("Seccomp:")) filtered = line.mid(8).trimmed() == "2";
            if (line.startsWith("NSpid:")) apart = line.mid(6).simplified().split(' ').size() > 1;
        }
        return filtered && apart;
    }

    // The engine's own record of a tab: its history, scroll position and typed text.
    Q_INVOKABLE bool saveTab(QWebEngineHistory *history, const QString &path) {
        QFile file(path);
        if (!file.open(QIODevice::WriteOnly)) return false;
        file.setPermissions(QFile::ReadOwner | QFile::WriteOwner);
        QDataStream out(&file);
        out << *history;
        return out.status() == QDataStream::Ok;
    }
    Q_INVOKABLE bool restoreTab(QWebEngineHistory *history, const QString &path) {
        QFile file(path);
        if (!file.open(QIODevice::ReadOnly)) return false;
        QDataStream in(&file);
        in >> *history;
        return in.status() == QDataStream::Ok;
    }
};

// Reads one line and nothing past it, so the next order still wakes the event loop.
static QJsonObject readLine() {
    std::string line;
    for (char c; ::read(0, &c, 1) == 1 && c != '\n';) line += c;
    return QJsonDocument::fromJson(QByteArray::fromStdString(line)).object();
}

int main(int argc, char **argv) {
    // Settings come on the first line of input. Proxy sign-ins never appear in the process list.
    Control control;
    control.options = readLine();
    const auto proxy = control.options["proxy"].toObject();

    QByteArrayList flags;
    if (!proxy.isEmpty()) {
        // Without this, a page can learn and use the direct connection through a video call.
        flags << "--force-webrtc-ip-handling-policy=disable_non_proxied_udp";
        // Send this computer's own addresses to the proxy too, instead of around it.
        if (control.options["loopbackThroughProxy"].toBool()) flags << "--proxy-bypass-list=<-loopback>";
    }
    if (const auto origins = control.options["testWorkerOrigins"].toString(); !origins.isEmpty())
        flags << "--unsafely-treat-insecure-origin-as-secure=" + origins.toUtf8();
    qputenv("QTWEBENGINE_CHROMIUM_FLAGS", flags.join(' '));

    QCoreApplication::setOrganizationName("GoreeCloud");
    QCoreApplication::setApplicationName("Browser proof");
    QtWebEngineQuick::initialize();
    QGuiApplication app(argc, argv);

    if (!proxy.isEmpty())
        QNetworkProxy::setApplicationProxy(QNetworkProxy(
            proxy["type"].toString() == "socks" ? QNetworkProxy::Socks5Proxy : QNetworkProxy::HttpProxy,
            proxy["host"].toString(), quint16(proxy["port"].toInt()),
            proxy["username"].toString(), proxy["password"].toString()));
    if (const auto dns = control.options["secureDns"].toString(); !dns.isEmpty())
        QWebEngineGlobalSettings::setDnsMode({QWebEngineGlobalSettings::SecureDnsMode::SecureOnly, {dns}});

    QQmlApplicationEngine engine;
    engine.rootContext()->setContextProperty("control", &control);
    engine.loadFromModule("GoreeCloud.BrowserProof", "Proof");
    if (engine.rootObjects().isEmpty()) return 1;
    QObject *root = engine.rootObjects().constFirst();

    QSocketNotifier input(0, QSocketNotifier::Read);
    QObject::connect(&input, &QSocketNotifier::activated, &app, [&] {
        const auto order = readLine();
        if (order.isEmpty()) return QCoreApplication::quit();
        if (order["do"].toString() == "picture")
            qobject_cast<QQuickWindow *>(root)->grabWindow().save(order["path"].toString());
        QVariant answer;
        QMetaObject::invokeMethod(root, "obey", Q_RETURN_ARG(QVariant, answer), Q_ARG(QVariant, QVariant(order.toVariantMap())));
        std::cout << answer.toString().toStdString() << std::endl;
    });
    return app.exec();
}

#include "main.moc"
