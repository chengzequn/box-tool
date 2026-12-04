use std::io;
use std::net::{SocketAddr, TcpStream, ToSocketAddrs};
use std::time::{Duration, Instant};

use serde::Serialize;

/// 单次最多探测的端口数量，与服务端保持一致。
const MAX_PORTS: usize = 16;

/// 超时下限与上限（毫秒）。
const MIN_TIMEOUT_MS: u64 = 200;

const MAX_TIMEOUT_MS: u64 = 10_000;

/// 单个端口的探测结果。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PortResultItem {
    port: u16,
    open: bool,
    elapsed_ms: u64,
    message: String,
}

/// 端口探测整体结果。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PortCheckResponse {
    host: String,
    elapsed_ms: u64,
    results: Vec<PortResultItem>,
}

/// DNS 解析结果。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DnsLookupResponse {
    domain: String,
    record_type: String,
    records: Vec<String>,
    elapsed_ms: u64,
}

/// 本地 TCP 端口探测：逐个尝试建立连接并记录耗时。
pub fn probe_port(host: &str, ports: &[u16], timeout_ms: u64) -> Result<PortCheckResponse, String> {
    let target = host.trim();
    if target.is_empty() {
        return Err("目标主机不能为空".to_string());
    }
    if ports.is_empty() {
        return Err("请至少提供 1 个端口".to_string());
    }
    if ports.len() > MAX_PORTS {
        return Err(format!("单次最多探测 {} 个端口", MAX_PORTS));
    }
    let timeout = Duration::from_millis(timeout_ms.clamp(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS));
    let overall = Instant::now();
    let mut results = Vec::with_capacity(ports.len());

    for &port in ports {
        let started = Instant::now();
        let mut open = false;
        let mut message = String::from("连接超时或被拒绝");

        match (target, port).to_socket_addrs() {
            Ok(addresses) => {
                for address in addresses {
                    match connect(&address, timeout) {
                        Ok(()) => {
                            open = true;
                            message = format!("连接 {} 成功", address);
                            break;
                        }
                        Err(error) => message = describe(&error),
                    }
                }
            }
            Err(error) => message = format!("地址解析失败: {}", error),
        }

        results.push(PortResultItem {
            port,
            open,
            elapsed_ms: elapsed(&started),
            message,
        });
    }

    Ok(PortCheckResponse {
        host: target.to_string(),
        elapsed_ms: elapsed(&overall),
        results,
    })
}

/// 本地解析 A / AAAA 记录，其余记录类型返回错误由前端回落服务端。
pub fn dns_lookup(host: &str, record_type: &str) -> Result<DnsLookupResponse, String> {
    let domain = host.trim();
    if domain.is_empty() {
        return Err("域名不能为空".to_string());
    }
    let upper = record_type.trim().to_uppercase();
    if upper != "A" && upper != "AAAA" {
        return Err(format!("本地通道仅支持 A / AAAA，{} 记录由服务端查询", upper));
    }
    let started = Instant::now();
    let addresses = (domain, 0u16)
        .to_socket_addrs()
        .map_err(|error| format!("解析失败: {}", error))?;

    let mut records: Vec<String> = Vec::new();
    for address in addresses {
        let ip = address.ip();
        let keep = match ip {
            std::net::IpAddr::V4(_) => upper == "A",
            std::net::IpAddr::V6(_) => upper == "AAAA",
        };
        if keep {
            let text = ip.to_string();
            if !records.contains(&text) {
                records.push(text);
            }
        }
    }
    if records.is_empty() {
        return Err(format!("未查询到 {} 记录", upper));
    }

    Ok(DnsLookupResponse {
        domain: domain.to_string(),
        record_type: upper,
        records,
        elapsed_ms: elapsed(&started),
    })
}

fn connect(address: &SocketAddr, timeout: Duration) -> io::Result<()> {
    TcpStream::connect_timeout(address, timeout).map(|_| ())
}

fn describe(error: &io::Error) -> String {
    match error.kind() {
        io::ErrorKind::TimedOut => "连接超时".to_string(),
        io::ErrorKind::ConnectionRefused => "连接被拒绝（端口未监听）".to_string(),
        io::ErrorKind::PermissionDenied => "无权限访问".to_string(),
        _ => format!("连接失败: {}", error),
    }
}

fn elapsed(started: &Instant) -> u64 {
    started.elapsed().as_millis() as u64
}
