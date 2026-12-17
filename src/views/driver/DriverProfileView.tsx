import { useEffect } from 'react'
import { Field } from '../../components/Field'
import { DocStatusBox } from '../../components/DocStatus'
import { FleetPhoto, Plate } from '../../components/FleetPhoto'
import { useAppData } from '../../context/AppDataContext'
import { useAuth } from '../../context/AuthContext'
import { useAction } from '../../hooks/useAction'
import { useForm, type Rules } from '../../hooks/useForm'
import { useMyFleet } from '../../hooks/useMyFleet'
import { cleanSpaces, formatPhone, phoneInput, titleCase } from '../../lib/format'
import { DOC_ACCEPT, DOC_HINT, docRule } from '../../lib/documents'
import { PHOTO_ACCEPT, PHOTO_HINT, photoCheck } from '../../lib/images'
import { intRule, personName, phoneCheck, RX, safeText } from '../../lib/validators'

const LICENSES = ['B', 'A1', 'A2', 'A3', 'A4', 'A5']
const MAX_YEAR = new Date().getFullYear() + 1
const DOC_FILE_HINT = <div className="filehint">{DOC_HINT} Si no eliges uno, se mantiene el actual.</div>
const PHOTO_FILE_HINT = <div className="filehint">{PHOTO_HINT} Si no eliges una, se mantiene la actual.</div>

/** Mensaje de éxito según qué archivos se adjuntaron */
const savedMsg = (base: string, doc: string, photo: boolean, hasDoc: boolean) =>
  [hasDoc ? doc : base, photo ? 'Foto actualizada.' : ''].filter(Boolean).join(' ')

type DriverKey = 'dName' | 'dPhone' | 'dLicense' | 'dDetail' | 'dDoc' | 'dPhoto'
const DRIVER_FIELDS: DriverKey[] = ['dName', 'dPhone', 'dLicense', 'dDetail', 'dDoc', 'dPhoto']

function MyDriverForm({ active }: { active: boolean }) {
  const { saveMyDriver } = useAppData()
  const { user, updateProfile } = useAuth()
  const { driver } = useMyFleet()
  const { busy, run } = useAction()

  const rules: Rules<DriverKey> = {
    dName: { required: true, minLen: 5, maxLen: 60, format: titleCase, check: personName },
    dPhone: { required: true, maxLen: 20, transform: phoneInput, format: formatPhone, check: phoneCheck },
    dLicense: { required: true },
    dDetail: { maxLen: 80, format: cleanSpaces, check: safeText },
    dDoc: { required: true, file: true, checkFile: docRule('driver', driver?.document) },
    dPhoto: { file: true, checkFile: photoCheck },
  }
  const initial = () => ({
    dName: driver?.name ?? user?.name ?? '',
    dPhone: driver?.phone ?? user?.phone ?? '',
    dLicense: driver?.license ?? '',
    dDetail: driver?.detail ?? '',
    dDoc: '',
    dPhoto: '',
  })
  const form = useForm(rules, initial())

  // Al entrar a la pestaña (o cuando llega la ficha del servidor) se muestran los datos guardados
  const driverKey = driver ? `${driver.id}-${driver.name}-${driver.license}` : ''
  useEffect(() => {
    if (!active) return
    form.reset(['dDoc', 'dPhoto'])
    form.setValues(initial())
    form.untouch(DRIVER_FIELDS)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [active, driverKey])

  async function save() {
    if (!user || !form.validate(DRIVER_FIELDS)) return
    const f = form.applyFormats(DRIVER_FIELDS)
    const docFile = form.files.dDoc
    const photoFile = form.files.dPhoto
    const name = f.dName.trim()
    const phone = formatPhone(f.dPhone)
    const ok = await run(
      async () => {
        await saveMyDriver({ name, phone, license: f.dLicense, detail: f.dDetail.trim() }, docFile, photoFile)
        // nombre y teléfono de la cuenta quedan iguales a los de la ficha de conductor
        if (name !== user.name || phone !== user.phone) await updateProfile({ name, phone })
      },
      savedMsg('Tus datos fueron guardados.', 'Datos guardados. Tu licencia quedó en revisión.', !!photoFile, !!docFile),
    )
    if (ok) form.reset(['dDoc', 'dPhoto'])
  }

  return (
    <div className="card">
      <h2>Mis datos de conductor</h2>
      {driver && (
        <div className="profile">
          <FleetPhoto entry={driver} />
          <div>
            <b>{driver.name}</b>
            <span className="hint">
              Licencia clase {driver.license} · {driver.phone}
              {driver.detail ? ' · ' + driver.detail : ''}
            </span>
          </div>
        </div>
      )}
      {driver && <DocStatusBox entry={driver} />}
      {!driver && (
        <div className="notice">Completa tus datos y adjunta tu licencia de conducir para que podamos aprobarte.</div>
      )}
      <div className="grid" style={{ marginTop: 14 }}>
        <Field form={form} name="dName" label="Nombre y apellido">
          <input {...form.bind('dName')} autoComplete="name" autoCapitalize="words" />
        </Field>
        <Field form={form} name="dPhone" label="Teléfono">
          <input type="tel" {...form.bind('dPhone')} placeholder="+56 9 1234 5678" inputMode="tel" autoComplete="tel" />
        </Field>
        <Field form={form} name="dLicense" label="Clase de licencia">
          <select {...form.bind('dLicense')}>
            <option value="">Selecciona…</option>
            {LICENSES.map(l => (
              <option key={l} value={l}>
                Clase {l}
              </option>
            ))}
          </select>
        </Field>
        <Field form={form} name="dDetail" label="Descripción (opcional)">
          <input {...form.bind('dDetail')} placeholder="Ej.: 10 años de experiencia, bilingüe" />
        </Field>
      </div>
      <Field form={form} name="dDoc" label="Licencia de conducir (foto o PDF)">
        <input type="file" {...form.bind('dDoc')} accept={DOC_ACCEPT} />
        {DOC_FILE_HINT}
      </Field>
      <Field form={form} name="dPhoto" label="Tu foto (opcional)">
        <input type="file" {...form.bind('dPhoto')} accept={PHOTO_ACCEPT} />
        {PHOTO_FILE_HINT}
      </Field>
      <button type="button" className="primary full" onClick={save} disabled={busy}>
        {busy ? 'Guardando…' : 'Guardar mis datos'}
      </button>
    </div>
  )
}

type VehicleKey = 'vName' | 'vPlate' | 'vYear' | 'vCapacity' | 'vDetail' | 'vDoc' | 'vPhoto'
const VEHICLE_FIELDS: VehicleKey[] = ['vName', 'vPlate', 'vYear', 'vCapacity', 'vDetail', 'vDoc', 'vPhoto']

function MyVehicleForm({ active }: { active: boolean }) {
  const { saveMyVehicle } = useAppData()
  const { driver, vehicle } = useMyFleet()
  const { busy, run } = useAction()

  const rules: Rules<VehicleKey> = {
    vName: {
      required: true,
      minLen: 2,
      maxLen: 50,
      format: cleanSpaces,
      check: v =>
        !RX.hasLetter.test(v)
          ? 'Ingresa la marca y el modelo (ej.: Hyundai Tucson).'
          : !RX.vehicleName.test(v)
            ? 'Solo se permiten letras, números, espacios, punto, guion y /.'
            : '',
    },
    vPlate: {
      required: true,
      maxLen: 8,
      transform: v => v.toUpperCase().replace(/[^A-Z0-9]/g, ''),
      check: v => (!RX.plate.test(v) ? 'Patente no válida. Formatos: ABCD12 (actual) o AB1234 (antigua).' : ''),
    },
    vYear: { required: true, check: intRule(1990, MAX_YEAR) },
    vCapacity: { required: true, check: intRule(1, 20, ' pasajeros') },
    vDetail: { maxLen: 80, format: cleanSpaces, check: safeText },
    vDoc: { required: true, file: true, checkFile: docRule('vehicle', vehicle?.document) },
    vPhoto: { file: true, checkFile: photoCheck },
  }
  const initial = () => ({
    vName: vehicle?.name ?? '',
    vPlate: vehicle?.plate ?? '',
    vYear: vehicle?.year ?? '',
    vCapacity: String(vehicle?.capacity ?? 4),
    vDetail: vehicle?.detail ?? '',
    vDoc: '',
    vPhoto: '',
  })
  const form = useForm(rules, initial())

  const vehicleKey = vehicle ? `${vehicle.id}-${vehicle.plate}-${vehicle.name}` : ''
  useEffect(() => {
    if (!active) return
    form.reset(['vDoc', 'vPhoto'])
    form.setValues(initial())
    form.untouch(VEHICLE_FIELDS)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [active, vehicleKey])

  async function save() {
    if (!form.validate(VEHICLE_FIELDS)) return
    const f = form.applyFormats(VEHICLE_FIELDS)
    const docFile = form.files.vDoc
    const photoFile = form.files.vPhoto
    const ok = await run(
      () =>
        saveMyVehicle(
          {
            name: f.vName.trim(),
            plate: f.vPlate.trim(),
            year: Number(f.vYear),
            capacity: Number(f.vCapacity),
            detail: f.vDetail.trim(),
          },
          docFile,
          photoFile,
        ),
      savedMsg('Datos del vehículo guardados.', 'Vehículo guardado. El permiso de circulación quedó en revisión.', !!photoFile, !!docFile),
    )
    if (ok) form.reset(['vDoc', 'vPhoto'])
  }

  return (
    <div className="card">
      <h2>Mi vehículo</h2>
      {!driver ? (
        <div className="notice">Primero guarda tus datos de conductor; después podrás registrar tu vehículo.</div>
      ) : vehicle ? (
        <div className="profile">
          <FleetPhoto entry={vehicle} />
          <div>
            <b>
              {vehicle.name} {vehicle.year}
            </b>
            <span className="hint">
              <Plate entry={vehicle} />
              {[vehicle.capacity && `${vehicle.capacity} pasajeros`, vehicle.detail].filter(Boolean).join(' · ')}
            </span>
          </div>
        </div>
      ) : (
        <div className="notice">
          Aún no registras un vehículo. Es necesario para servicios de traslado y debes adjuntar su permiso de
          circulación vigente.
        </div>
      )}
      {vehicle && <DocStatusBox entry={vehicle} />}
      {driver && (
        <>
          <div className="grid" style={{ marginTop: 14 }}>
            <Field form={form} name="vName" label="Marca y modelo">
              <input {...form.bind('vName')} placeholder="Ej.: Hyundai Tucson" />
            </Field>
            <Field form={form} name="vPlate" label="Patente">
              <input
                {...form.bind('vPlate')}
                placeholder="Ej.: ABCD12"
                autoCapitalize="characters"
                autoComplete="off"
                spellCheck={false}
              />
            </Field>
            <Field form={form} name="vYear" label="Año">
              <input type="number" {...form.bind('vYear')} inputMode="numeric" min={1990} max={MAX_YEAR} step={1} />
            </Field>
            <Field form={form} name="vCapacity" label="Pasajeros">
              <input type="number" {...form.bind('vCapacity')} inputMode="numeric" min={1} max={20} step={1} />
            </Field>
          </div>
          <Field form={form} name="vDetail" label="Descripción (opcional)">
            <input {...form.bind('vDetail')} placeholder="Ej.: color gris, maletero amplio" />
          </Field>
          <Field form={form} name="vDoc" label="Permiso de circulación (foto o PDF)">
            <input type="file" {...form.bind('vDoc')} accept={DOC_ACCEPT} />
            {DOC_FILE_HINT}
          </Field>
          <Field form={form} name="vPhoto" label="Foto del vehículo (opcional)">
            <input type="file" {...form.bind('vPhoto')} accept={PHOTO_ACCEPT} />
            {PHOTO_FILE_HINT}
          </Field>
          <button type="button" className="primary full" onClick={save} disabled={busy}>
            {busy ? 'Guardando…' : 'Guardar vehículo'}
          </button>
        </>
      )}
    </div>
  )
}

export function DriverProfileView({ hidden }: { hidden: boolean }) {
  return (
    <section id="driver" className={hidden ? 'hidden' : undefined}>
      <MyDriverForm active={!hidden} />
      <MyVehicleForm active={!hidden} />
    </section>
  )
}
