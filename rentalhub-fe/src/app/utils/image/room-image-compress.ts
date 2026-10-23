const TARGET_MAX_EDGE = 1920;
const JPEG_QUALITY = 0.85;
const COMPRESS_THRESHOLD_BYTES = 1.5 * 1024 * 1024;

/**
 * Giảm kích thước ảnh ngay trên trình duyệt trước khi gửi lên API.
 * Ảnh lớn được thu về tối đa 1920px và mã hoá JPEG, khớp với cách backend xử lý.
 * Nếu trình duyệt không hỗ trợ hoặc nén lỗi, giữ nguyên tệp gốc để không chặn luồng tải.
 */
export async function prepareRoomImagesForUpload(files: File[]): Promise<File[]> {
  const prepared: File[] = [];

  for (const file of files) {
    prepared.push(await compressRoomImage(file));
  }

  return prepared;
}

async function compressRoomImage(file: File): Promise<File> {
  const type = file.type.toLowerCase();
  if (
    (type !== 'image/jpeg' && type !== 'image/png') ||
    file.size <= COMPRESS_THRESHOLD_BYTES ||
    typeof createImageBitmap !== 'function'
  ) {
    return file;
  }

  let bitmap: ImageBitmap | null = null;

  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
    const scale = Math.min(1, TARGET_MAX_EDGE / Math.max(bitmap.width, bitmap.height));
    const width = Math.max(1, Math.round(bitmap.width * scale));
    const height = Math.max(1, Math.round(bitmap.height * scale));

    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;

    const context = canvas.getContext('2d');
    if (!context) return file;

    // Backend chuyển ảnh sang JPEG trên nền trắng, nên nén phía client cũng dùng nền trắng.
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, width, height);
    context.drawImage(bitmap, 0, 0, width, height);

    const blob = await canvasToBlob(canvas, 'image/jpeg', JPEG_QUALITY);
    if (!blob || blob.size >= file.size) return file;

    const name = file.name.replace(/\.[^.]+$/, '') + '.jpg';
    return new File([blob], name, { type: 'image/jpeg', lastModified: file.lastModified });
  } catch {
    return file;
  } finally {
    bitmap?.close();
  }
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
}
