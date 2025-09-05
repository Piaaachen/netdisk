package com.pia.netdisk;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

public class SimpleWebDisk {
	private static final String UPLOAD_DIR = "webdisk_files";
	private static final int PORT = 8080;
	private static final int MAX_FILE_SIZE = 100 * 1024 * 1024; // 100MB max file size

	public static void main(String[] args) throws IOException {
		// 创建上传目录
		File uploadDir = new File(UPLOAD_DIR);
		if (!uploadDir.exists()) {
			uploadDir.mkdir();
		}

		// 创建HTTP服务器
		HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
		server.createContext("/", new RootHandler());
		server.createContext("/upload", new UploadHandler());
		server.createContext("/download", new DownloadHandler());
		server.createContext("/delete", new DeleteHandler());
		server.setExecutor(Executors.newCachedThreadPool());
		server.start();

		System.out.println("服务器已启动，访问地址: http://localhost:" + PORT);
		System.out.println("文件存储目录: " + uploadDir.getAbsolutePath());
	}

	// 根处理器 - 提供HTML界面
	static class RootHandler implements HttpHandler {
		@Override
		public void handle(HttpExchange exchange) throws IOException {
			if ("GET".equals(exchange.getRequestMethod())) {
				String response = "<!DOCTYPE html>" +
						"<html>" +
						"<head>" +
						"<meta charset=\"UTF-8\">" +
						"<title>简易网盘</title>" +
						"<style>" +
						"body { font-family: Arial, sans-serif; margin: 40px; background-color: #f5f5f5; }" +
						".container { max-width: 800px; margin: 0 auto; background: white; padding: 20px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }" +
						"h1 { color: #333; text-align: center; }" +
						"form { margin: 20px 0; padding: 20px; border: 2px dashed #ccc; border-radius: 8px; text-align: center; }" +
						"input[type=file] { margin: 10px 0; padding: 10px; }" +
						"input[type=submit] { background: #4CAF50; color: white; padding: 10px 20px; border: none; border-radius: 4px; cursor: pointer; font-size: 16px; }" +
						"input[type=submit]:hover { background: #45a049; }" +
						".file-list { margin-top: 30px; }" +
						"ul { list-style-type: none; padding: 0; }" +
						"li { padding: 12px; border-bottom: 1px solid #eee; display: flex; justify-content: space-between; align-items: center; }" +
						"li:hover { background-color: #f9f9f9; }" +
						"a { color: #2196F3; text-decoration: none; }" +
						"a:hover { text-decoration: underline; }" +
						".delete-btn { color: #f44336; cursor: pointer; margin-left: 15px; }" +
						".file-size { color: #777; font-size: 14px; }" +
						".message { padding: 10px; margin: 10px 0; border-radius: 4px; }" +
						".success { background-color: #dff0d8; color: #3c763d; }" +
						".error { background-color: #f2dede; color: #a94442; }" +
						"</style>" +
						"</head>" +
						"<body>" +
						"<div class='container'>" +
						"<h1>简易网盘</h1>" +
						"<form method='post' action='/upload' enctype='multipart/form-data' onsubmit='return validateForm()'>" +
						"<h3>上传文件</h3>" +
						"<input type='file' name='file' id='fileInput' multiple>" +
						"<br>" +
						"<input type='submit' value='上传文件'>" +
						"</form>" +
						"<div class='file-list'>" +
						"<h3>文件列表</h3>" +
						"<ul>" + getFileList() + "</ul>" +
						"</div>" +
						"</div>" +
						"<script>" +
						"function validateForm() {" +
						"  var fileInput = document.getElementById('fileInput');" +
						"  if (fileInput.files.length === 0) {" +
						"    alert('请选择要上传的文件');" +
						"    return false;" +
						"  }" +
						"  return true;" +
						"}" +
						"function confirmDelete(filename) {" +
						"  return confirm('确定要删除 \"' + filename + '\" 吗？');" +
						"}" +
						"</script>" +
						"</body>" +
						"</html>";

				// 设置UTF-8编码响应头
				exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
				byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
				exchange.sendResponseHeaders(200, responseBytes.length);
				OutputStream os = exchange.getResponseBody();
				os.write(responseBytes);
				os.close();
			}
		}

		private String getFileList() {
			File folder = new File(UPLOAD_DIR);
			File[] files = folder.listFiles();
			StringBuilder sb = new StringBuilder();

			if (files != null && files.length > 0) {
				for (File file : files) {
					if (file.isFile()) {
						String encodedFilename = URLEncoder.encode(file.getName(), StandardCharsets.UTF_8);
						sb.append("<li>")
								.append("<div>")
								.append("<a href='/download?file=").append(encodedFilename).append("'>")
								.append(file.getName())
								.append("</a>")
								.append("<span class='file-size'>").append(formatFileSize(file.length())).append("</span>")
								.append("</div>")
								.append("<a class='delete-btn' href='/delete?file=").append(encodedFilename)
								.append("' onclick='return confirmDelete(\"").append(file.getName()).append("\")'>删除</a>")
								.append("</li>");
					}
				}
			} else {
				sb.append("<li>暂无文件</li>");
			}

			return sb.toString();
		}

		private String formatFileSize(long size) {
			if (size < 1024) return size + " B";
			if (size < 1024 * 1024) return (size / 1024) + " KB";
			return (size / (1024 * 1024)) + " MB";
		}
	}

	// 文件上传处理器 - 使用更简单的实现
	static class UploadHandler implements HttpHandler {
		@Override
		public void handle(HttpExchange exchange) throws IOException {
			if ("POST".equals(exchange.getRequestMethod())) {
				try {
					// 获取Content-Type头
					String contentType = exchange.getRequestHeaders().getFirst("Content-Type");

					// 检查是否是multipart表单
					if (contentType == null || !contentType.startsWith("multipart/form-data")) {
						sendErrorResponse(exchange, 400, "无效的请求类型");
						return;
					}

					// 解析边界字符串
					String boundary = extractBoundary(contentType);
					if (boundary == null) {
						sendErrorResponse(exchange, 400, "无法解析边界");
						return;
					}

					// 读取请求体
					ByteArrayOutputStream requestBody = new ByteArrayOutputStream();
					byte[] buffer = new byte[4096];
					int bytesRead;
					InputStream is = exchange.getRequestBody();
					while ((bytesRead = is.read(buffer)) != -1) {
						requestBody.write(buffer, 0, bytesRead);
					}

					byte[] bodyBytes = requestBody.toByteArray();

					// 解析multipart数据
					List<FormDataPart> parts = parseMultipartData(bodyBytes, boundary.getBytes(StandardCharsets.UTF_8));

					// 处理文件上传
					for (FormDataPart part : parts) {
						if (part.filename != null && !part.filename.isEmpty() && part.data.length > 0) {
							// 处理中文文件名
							String filename = new String(part.filename.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);

							// 安全检查：防止路径遍历攻击
							if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
								continue;
							}

							// 检查文件大小
							if (part.data.length > MAX_FILE_SIZE) {
								sendErrorResponse(exchange, 413, "文件太大: " + filename);
								return;
							}

							Path filePath = Paths.get(UPLOAD_DIR, filename);
							Files.write(filePath, part.data);
						}
					}

					// 重定向回首页
					exchange.getResponseHeaders().set("Location", "/");
					exchange.sendResponseHeaders(302, -1);
					exchange.close();

				} catch (Exception e) {
					e.printStackTrace();
					sendErrorResponse(exchange, 500, "服务器错误: " + e.getMessage());
				}
			} else {
				sendErrorResponse(exchange, 405, "方法不允许");
			}
		}

		private String extractBoundary(String contentType) {
			String[] parts = contentType.split(";");
			for (String part : parts) {
				part = part.trim();
				if (part.startsWith("boundary=")) {
					return part.substring("boundary=".length());
				}
			}
			return null;
		}

		private List<FormDataPart> parseMultipartData(byte[] data, byte[] boundary) throws IOException {
			List<FormDataPart> parts = new ArrayList<>();
			byte[] fullBoundary = new byte[boundary.length + 2];
			fullBoundary[0] = '-';
			fullBoundary[1] = '-';
			System.arraycopy(boundary, 0, fullBoundary, 2, boundary.length);

			int position = 0;
			while (position < data.length) {
				// 查找边界
				int boundaryPos = indexOf(data, fullBoundary, position);
				if (boundaryPos == -1) break;

				// 移动到下一个部分
				position = boundaryPos + fullBoundary.length;
				if (position >= data.length) break;

				// 跳过CRLF
				if (data[position] == '\r') position++;
				if (data[position] == '\n') position++;

				// 解析头部
				int headerEnd = indexOf(data, "\r\n\r\n".getBytes(StandardCharsets.UTF_8), position);
				if (headerEnd == -1) break;

				String headers = new String(data, position, headerEnd - position, StandardCharsets.UTF_8);
				position = headerEnd + 4; // 跳过 \r\n\r\n

				// 查找下一个边界
				int nextBoundaryPos = indexOf(data, fullBoundary, position);
				if (nextBoundaryPos == -1) break;

				// 提取数据 (减去末尾的 \r\n)
				int dataEnd = nextBoundaryPos - 2;
				if (dataEnd < position) break;

				byte[] partData = new byte[dataEnd - position];
				System.arraycopy(data, position, partData, 0, partData.length);

				// 解析文件名
				String filename = extractFilename(headers);

				parts.add(new FormDataPart(filename, partData));

				position = nextBoundaryPos;
			}

			return parts;
		}

		private int indexOf(byte[] array, byte[] target, int start) {
			if (target.length == 0) return start;

			outer:
			for (int i = start; i <= array.length - target.length; i++) {
				for (int j = 0; j < target.length; j++) {
					if (array[i + j] != target[j]) {
						continue outer;
					}
				}
				return i;
			}
			return -1;
		}

		private String extractFilename(String headers) {
			String[] lines = headers.split("\r\n");
			for (String line : lines) {
				if (line.toLowerCase().startsWith("content-disposition:")) {
					String[] parts = line.split(";");
					for (String part : parts) {
						part = part.trim();
						if (part.startsWith("filename=")) {
							String filename = part.substring("filename=".length());
							if (filename.startsWith("\"") && filename.endsWith("\"")) {
								filename = filename.substring(1, filename.length() - 1);
							}
							return filename;
						}
					}
				}
			}
			return null;
		}

		private void sendErrorResponse(HttpExchange exchange, int code, String message) throws IOException {
			String response = "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>错误</title></head><body>" +
					"<h1>错误 " + code + "</h1><p>" + message + "</p>" +
					"<p><a href='/'>返回首页</a></p></body></html>";

			exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
			byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(code, responseBytes.length);
			OutputStream os = exchange.getResponseBody();
			os.write(responseBytes);
			os.close();
		}
	}

	// 文件下载处理器
	static class DownloadHandler implements HttpHandler {
		@Override
		public void handle(HttpExchange exchange) throws IOException {
			if ("GET".equals(exchange.getRequestMethod())) {
				String query = exchange.getRequestURI().getQuery();
				if (query != null && query.startsWith("file=")) {
					String filename = query.substring(5);
					// 处理URL编码的文件名
					filename = URLDecoder.decode(filename, StandardCharsets.UTF_8);

					// 安全检查：防止路径遍历攻击
					if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
						sendErrorResponse(exchange, 400, "无效的文件名");
						return;
					}

					File file = new File(UPLOAD_DIR, filename);

					if (file.exists() && file.isFile()) {
						// 设置响应头，处理中文文件名
						String encodedFilename = URLEncoder.encode(file.getName(), StandardCharsets.UTF_8);
						exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
						exchange.getResponseHeaders().set("Content-Disposition",
								"attachment; filename=\"" + encodedFilename + "\"; filename*=utf-8''" + encodedFilename);
						exchange.sendResponseHeaders(200, file.length());

						try (FileInputStream fis = new FileInputStream(file);
							 OutputStream os = exchange.getResponseBody()) {
							byte[] buffer = new byte[4096];
							int bytesRead;
							while ((bytesRead = fis.read(buffer)) != -1) {
								os.write(buffer, 0, bytesRead);
							}
						}
						return;
					}
				}

				// 文件不存在
				sendErrorResponse(exchange, 404, "文件不存在");
			} else {
				sendErrorResponse(exchange, 405, "方法不允许");
			}
		}

		private void sendErrorResponse(HttpExchange exchange, int code, String message) throws IOException {
			String response = "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>错误</title></head><body>" +
					"<h1>错误 " + code + "</h1><p>" + message + "</p>" +
					"<p><a href='/'>返回首页</a></p></body></html>";

			exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
			byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(code, responseBytes.length);
			OutputStream os = exchange.getResponseBody();
			os.write(responseBytes);
			os.close();
		}
	}

	// 文件删除处理器
	static class DeleteHandler implements HttpHandler {
		@Override
		public void handle(HttpExchange exchange) throws IOException {
			if ("GET".equals(exchange.getRequestMethod())) {
				String query = exchange.getRequestURI().getQuery();
				if (query != null && query.startsWith("file=")) {
					String filename = query.substring(5);
					// 处理URL编码的文件名
					filename = URLDecoder.decode(filename, StandardCharsets.UTF_8);

					// 安全检查：防止路径遍历攻击
					if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
						sendErrorResponse(exchange, 400, "无效的文件名");
						return;
					}

					File file = new File(UPLOAD_DIR, filename);

					if (file.exists() && file.isFile()) {
						if (file.delete()) {
							// 重定向回首页
							exchange.getResponseHeaders().set("Location", "/");
							exchange.sendResponseHeaders(302, -1);
							exchange.close();
							return;
						} else {
							sendErrorResponse(exchange, 500, "删除文件失败");
							return;
						}
					}
				}

				// 文件不存在
				sendErrorResponse(exchange, 404, "文件不存在");
			} else {
				sendErrorResponse(exchange, 405, "方法不允许");
			}
		}

		private void sendErrorResponse(HttpExchange exchange, int code, String message) throws IOException {
			String response = "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>错误</title></head><body>" +
					"<h1>错误 " + code + "</h1><p>" + message + "</p>" +
					"<p><a href='/'>返回首页</a></p></body></html>";

			exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
			byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(code, responseBytes.length);
			OutputStream os = exchange.getResponseBody();
			os.write(responseBytes);
			os.close();
		}
	}

	// 辅助类：存储表单数据部分
	static class FormDataPart {
		String filename;
		byte[] data;

		FormDataPart(String filename, byte[] data) {
			this.filename = filename;
			this.data = data;
		}
	}
}