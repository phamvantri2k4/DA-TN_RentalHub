export interface RoomFormValue {
  name: string;
  description: string;
  price: number | null;
  deposit: number | string | null;
  area: number | string | null;
}

export function emptyRoomForm(): RoomFormValue {
  return {
    name: '',
    description: '',
    price: null,
    deposit: '',
    area: ''
  };
}

/** Client-side validation for the create/update room form, aligned with the backend constraints. */
export function validateRoomForm(form: RoomFormValue): Record<string, string> {
  const errors: Record<string, string> = {};
  const name = form.name.trim();
  const description = form.description.trim();
  const price = form.price;
  const deposit = form.deposit;
  const area = form.area;

  if (!name) errors['name'] = 'Vui lòng nhập tên phòng';
  else if (name.length > 200) errors['name'] = 'Tên phòng tối đa 200 ký tự';

  if (description.length > 2000) errors['description'] = 'Mô tả tối đa 2000 ký tự';

  if (price === null) errors['price'] = 'Vui lòng nhập giá thuê';
  else if (Number.isNaN(price) || price < 0) errors['price'] = 'Giá thuê phải là số không âm';
  else if (price > 9999999999999999.99) errors['price'] = 'Giá thuê quá lớn';

  if (deposit !== '' && deposit !== null) {
    const depositValue = Number(deposit);
    if (Number.isNaN(depositValue) || depositValue < 0) {
      errors['deposit'] = 'Tiền cọc phải là số không âm';
    } else if (depositValue > 9999999999999999.99) {
      errors['deposit'] = 'Tiền cọc quá lớn';
    }
  }

  if (area !== '' && area !== null) {
    const areaValue = Number(area);
    if (Number.isNaN(areaValue) || areaValue <= 0) {
      errors['area'] = 'Diện tích phải là số lớn hơn 0';
    } else if (areaValue > 999999.99) {
      errors['area'] = 'Diện tích quá lớn';
    }
  }

  return errors;
}
