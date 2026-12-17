/** Fotos del conductor y del vehículo (CP-CON-02): se validan y se comprimen en el navegador antes de subirlas */

export const PHOTO_ACCEPT = 'image/jpeg,image/png,image/webp'
export const PHOTO_HINT = 'Foto JPG, PNG o WEBP. Se ajusta automáticamente a un tamaño liviano.'
const TYPES = ['image/jpeg', 'image/png', 'image/webp']
const MAX_ORIGINAL = 15 * 1024 * 1024

export const photoCheck = (file: File | null) =>
  !file
    ? ''
    : !TYPES.includes(file.type)
      ? 'La foto debe ser JPG, PNG o WEBP.'
      : file.size > MAX_ORIGINAL
        ? 'La foto no puede superar los 15 MB.'
        : ''

/** Reduce la foto a un máximo de 1024 px por lado en JPEG (≈ 100–250 kB) */
export async function compressPhoto(file: File, max = 1024, quality = 0.82): Promise<File> {
  const bitmap = await createImageBitmap(file)
  const scale = Math.min(1, max / Math.max(bitmap.width, bitmap.height))
  const canvas = document.createElement('canvas')
  canvas.width = Math.round(bitmap.width * scale)
  canvas.height = Math.round(bitmap.height * scale)
  const ctx = canvas.getContext('2d')
  if (!ctx) return file
  ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', quality))
  return blob ? new File([blob], 'foto.jpg', { type: 'image/jpeg' }) : file
}
